package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.provider.ProviderStatus
import com.motionme.provider.VideoProvider
import org.slf4j.LoggerFactory
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * Fecha o ciclo dos jobs: consulta o provedor dos PROCESSING e estorna PENDING "orfaos"
 * (processo caiu entre o debito e o submit). Todas as transicoes sao idempotentes, entao
 * multiplas instancias rodando o worker nao causam estorno/credito duplicado.
 */
@Component
class JobWorker(
    private val jdbc: JdbcClient,
    private val generation: GenerationService,
    private val provider: VideoProvider,
    private val storage: com.motionme.storage.ObjectStorage,
    private val props: AppProperties,
    private val archiver: ResultArchiver,
    private val exports: ExportService,
    private val notifier: ReadyNotifier,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    // Tres ciclos independentes (cada um nunca se sobrepoe a si proprio): um export ffmpeg lento ou um download preso
    // nao pode atrasar a deteccao de videos prontos nem os estornos por timeout. Requer scheduling.pool.size > 1.
    @Scheduled(fixedDelayString = "\${app.worker.poll-interval-ms}", initialDelayString = "\${app.worker.poll-interval-ms}")
    fun pollTick() = guarded("poll") {
        pollProcessing()
        expireStalePending()
        expireStaleProcessing()
        notifier.notifyReady()
    }

    @Scheduled(fixedDelayString = "\${app.worker.poll-interval-ms}", initialDelayString = "\${app.worker.poll-interval-ms}")
    fun archiveTick() = guarded("archive") { archiver.archivePending() }

    @Scheduled(fixedDelayString = "\${app.worker.poll-interval-ms}", initialDelayString = "\${app.worker.poll-interval-ms}")
    fun exportTick() = guarded("export") { exports.exportPending() }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    fun housekeepingTick() = guarded("housekeeping") {
        purgeExpiredResults()
        purgeOldUploads()
    }

    /** Tudo de uma vez, em serie (usado por testes e por quem precise de forcar um ciclo completo). */
    fun tick() {
        pollTick(); archiveTick(); exportTick(); housekeepingTick()
    }

    private fun guarded(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            log.error("JobWorker {} cycle failed", name, e)
        }
    }

    /**
     * Consulta o provedor dos jobs PROCESSING. Justo: os consultados ha mais tempo primeiro (last_polled_at), para que
     * com mais de POLL_BATCH jobs em curso nenhum fique sem ser consultado (e estornado por timeout com o provedor a cobrar).
     * Em paralelo, para que um provedor lento nao transforme um ciclo em minutos.
     */
    fun pollProcessing() {
        val jobs = jdbc.sql(
            """UPDATE generation_jobs SET last_polled_at = now() WHERE id IN (
                 SELECT id FROM generation_jobs WHERE status = 'PROCESSING' AND provider = :p
                 ORDER BY last_polled_at NULLS FIRST, created_at LIMIT :n FOR UPDATE SKIP LOCKED)
               RETURNING id, provider_job_id""",
        ).param("p", provider.name).param("n", POLL_BATCH)
            .query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getString(2) }.list()
        if (jobs.isEmpty()) return
        val pool = java.util.concurrent.Executors.newFixedThreadPool(minOf(POLL_PARALLELISM, jobs.size))
        try {
            jobs.map { (jobId, providerJobId) -> pool.submit { pollOne(jobId, providerJobId) } }.forEach {
                try { it.get() } catch (e: Exception) { log.warn("Polling task failed: {}", e.message) }
            }
        } finally {
            pool.shutdown()
        }
    }

    private fun pollOne(jobId: UUID, providerJobId: String) {
        try {
            when (val s = provider.poll(providerJobId)) {
                ProviderStatus.Processing -> Unit
                is ProviderStatus.Succeeded -> generation.markSucceeded(jobId, s.resultUrl)
                is ProviderStatus.Failed -> generation.failAndRefund(jobId, s.reason)
            }
        } catch (e: Exception) {
            log.warn("Polling job {} failed, will retry: {}", jobId, e.message)
        }
    }

    private companion object {
        const val POLL_BATCH = 100
        const val POLL_PARALLELISM = 8
    }

    /**
     * Retencao da biblioteca (ADR-017): apaga o link do resultado de quem passou de expires_at.
     * Idempotente e em lotes; o historico financeiro (ledger) nao e tocado.
     * Quando o resultado passar a ser copiado para o nosso storage (SEC-L2-06), apagar o objeto aqui tambem.
     */
    fun purgeExpiredResults(): Int {
        val rows = jdbc.sql(
            "SELECT id, user_id, result_key, cover_count, clean_key FROM generation_jobs WHERE purged_at IS NULL AND expires_at IS NOT NULL AND expires_at <= now() " +
                "ORDER BY expires_at LIMIT 200",
        ).query { rs, _ -> listOf(rs.getObject(1, UUID::class.java), rs.getObject(2, UUID::class.java), rs.getString(3), rs.getInt(4), rs.getString(5)) }.list()
        var n = 0
        for (r in rows) {
            val id = r[0] as UUID
            val key = r[2] as String?
            try {
                // Apaga os objetos ANTES de marcar: se falhar, a linha fica por marcar e o proximo ciclo repete.
                if (key != null) storage.delete(key)
                (r[4] as String?)?.let { storage.delete(it) } // copia sem marca de agua
                ExportKeys.all(r[1] as UUID, id, r[3] as Int).forEach { storage.delete(it) }
                n += jdbc.sql("UPDATE generation_jobs SET result_url = NULL, result_key = NULL, clean_key = NULL, export_ready_at = NULL, cover_count = 0, purged_at = now() WHERE id = :id AND purged_at IS NULL")
                    .param("id", id).update()
            } catch (e: Exception) {
                log.error("event=result_purge_failed job={} key={}", id, key, e)
            }
        }
        if (n > 0) log.info("Library retention: purged {} expired results", n)
        return n
    }

    /**
     * Minimizacao RGPD: fotos e videos de referencia enviados sao apagados do storage apos `upload.retention-days`.
     * So assets sem job em curso. Falha ao apagar = log e nova tentativa no proximo ciclo (a linha so e marcada apos apagar).
     */
    fun purgeOldUploads(): Int {
        val rows = jdbc.sql(
            """SELECT id, storage_key FROM assets a WHERE purged_at IS NULL AND (created_at < now() - make_interval(days => :d)
                 OR EXISTS (SELECT 1 FROM users u WHERE u.id = a.user_id AND u.deleted_at IS NOT NULL))
               AND NOT EXISTS (SELECT 1 FROM generation_jobs j WHERE j.status IN ('PENDING','PROCESSING')
                               AND (j.photo_asset_id = a.id OR j.reference_video_asset_id = a.id
                                    OR EXISTS (SELECT 1 FROM job_person_photos pp WHERE pp.job_id = j.id AND pp.photo_asset_id = a.id)))
               ORDER BY created_at LIMIT 100""",
        ).param("d", props.upload.retentionDays.coerceIn(1, 365).toInt()).query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getString(2) }.list()
        var n = 0
        for ((id, key) in rows) {
            try {
                storage.delete(key)
                jdbc.sql("UPDATE assets SET purged_at = now() WHERE id = :id").param("id", id).update()
                n++
            } catch (e: Exception) {
                log.error("event=upload_purge_failed asset={} key={}", id, key, e)
            }
        }
        if (n > 0) log.info("Upload retention: purged {} files", n)
        return n
    }

    /**
     * Teste real no fal.ai: 15 s de video demoram ~5 min. Um job que fica PROCESSING muito mais do que isso (provedor
     * nunca respondeu) nao pode prender as moedas para sempre: estorna ao fim de processing-timeout (default 30 min).
     * Se o provedor ainda concluir depois, o custo e nosso (logado) - preferivel a reter moedas do utilizador.
     */
    fun expireStaleProcessing() {
        val ids = jdbc.sql(
            "SELECT id FROM generation_jobs WHERE status = 'PROCESSING' AND updated_at < now() - make_interval(secs => :s) ORDER BY updated_at LIMIT 200",
        ).param("s", props.worker.processingTimeoutSeconds.toDouble()).query { rs, _ -> rs.getObject(1, UUID::class.java) }.list()
        ids.forEach {
            log.error("event=job_processing_timeout job={} - possivel custo no provedor, REVISAO HUMANA", it)
            generation.failAndRefund(it, "Provider timed out")
        }
    }

    fun expireStalePending() {
        val ids = jdbc.sql(
            "SELECT id FROM generation_jobs WHERE status = 'PENDING' AND updated_at < now() - make_interval(secs => :s) LIMIT 50",
        ).param("s", props.worker.pendingTimeoutSeconds.toDouble()).query { rs, _ -> rs.getObject(1, UUID::class.java) }.list()
        ids.forEach { generation.failAndRefund(it, "Submission timed out") }
    }
}
