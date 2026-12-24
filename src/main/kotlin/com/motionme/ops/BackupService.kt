package com.motionme.ops

import com.motionme.config.AppProperties
import com.motionme.exception.ConflictException
import com.motionme.exception.NotFoundException
import com.motionme.service.OpsAlerts
import com.motionme.storage.ObjectStorage
import org.flywaydb.core.Flyway
import org.postgresql.PGConnection
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.dao.DuplicateKeyException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.sql.Connection
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.zip.GZIPOutputStream
import javax.sql.DataSource

/**
 * Copia de seguranca da base de dados: um ficheiro .sql.gz restauravel com `psql`, guardado no storage privado.
 * - Le tudo na MESMA fotografia (REPEATABLE READ, so leitura): saldos e movimentos batem certo entre si.
 * - Corre com a role de runtime (so SELECT): nao precisa da credencial dona da base.
 * - So conta como feita depois de descarregada outra vez e comparada (SHA-256).
 * O restauro e manual e de proposito fora da app: apaga dados, por isso e decisao de uma pessoa (memory/deploy-runbook.md).
 */
@Service
class BackupService(
    private val dataSource: DataSource,
    private val jdbc: JdbcClient,
    private val storage: ObjectStorage,
    private val alerts: OpsAlerts,
    private val flyway: ObjectProvider<Flyway>,
    private val props: AppProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private class Dump(val tables: Int, val rows: Long)

    /**
     * Uma copia por dia. Em vez de uma hora fixa, pergunta de 15 em 15 min se a ultima boa ja tem 24 h: um deploy ou
     * uma queda a hora marcada nao faz saltar o dia. Depois de uma falha espera 1 h antes de tentar de novo.
     */
    @Scheduled(fixedDelay = 900_000, initialDelay = 300_000)
    fun runIfDue() {
        try {
            val due = jdbc.sql(
                """SELECT NOT EXISTS (SELECT 1 FROM backup_dumps WHERE status = 'SUCCESS' AND started_at > now() - interval '24 hours')
                      AND NOT EXISTS (SELECT 1 FROM backup_dumps WHERE started_at > now() - interval '1 hour')""",
            ).query { rs, _ -> rs.getBoolean(1) }.single()
            if (due) execute(begin("SCHEDULED", null))
        } catch (e: ConflictException) {
            log.info("event=backup_skipped reason=already_running")
        } catch (e: Exception) {
            log.error("event=backup_schedule_failed", e)
        }
    }

    /** Pedido no painel: devolve logo o id e trabalha em segundo plano (o painel vai perguntando). */
    fun startManual(actor: String?): UUID {
        val id = begin("MANUAL", actor)
        Thread.ofVirtual().name("backup-$id").start { execute(id) }
        return id
    }

    /** Reserva a vez. O indice unico garante uma copia de cada vez em todas as replicas. */
    fun begin(trigger: String, actor: String?): UUID {
        // Processo que morreu a meio: liberta a vez, senao nunca mais havia copias.
        jdbc.sql("UPDATE backup_dumps SET status = 'FAILED', error = 'Interrompida (a app reiniciou a meio)', finished_at = now() WHERE status = 'RUNNING' AND started_at < now() - interval '30 minutes'").update()
        val id = UUID.randomUUID()
        val name = "motionme-${STAMP.format(Instant.now())}-${id.toString().take(8)}.sql.gz"
        try {
            jdbc.sql("INSERT INTO backup_dumps (id, file_name, storage_key, status, trigger_type, triggered_by) VALUES (:id, :n, :k, 'RUNNING', :t, :a)")
                .param("id", id).param("n", name).param("k", "$PREFIX$name").param("t", trigger).param("a", actor?.take(160)).update()
        } catch (e: DuplicateKeyException) {
            throw ConflictException("A backup is already running")
        }
        return id
    }

    /** Faz a copia reservada por [begin]. Nunca lanca: o resultado fica no registo (e em alerta, se falhar). */
    fun execute(id: UUID): Boolean {
        val file = Files.createTempFile("motionme-dump", ".sql.gz")
        val check = Files.createTempFile("motionme-dump-check", ".sql.gz")
        try {
            val key = jdbc.sql("SELECT storage_key FROM backup_dumps WHERE id = :id").param("id", id).query { rs, _ -> rs.getString(1) }.single()
            val dump = Files.newOutputStream(file).use { write(it) }
            val size = Files.size(file)
            val hash = sha256(file)
            Files.newInputStream(file).use { storage.put(key, "application/gzip", it, size) }
            storage.download(key, check)
            check(sha256(check) == hash) { "The stored file does not match the dump" }
            jdbc.sql("UPDATE backup_dumps SET status = 'SUCCESS', size_bytes = :s, table_count = :t, row_count = :r, sha256 = :h, finished_at = now() WHERE id = :id")
                .param("s", size).param("t", dump.tables).param("r", dump.rows).param("h", hash).param("id", id).update()
            log.info("event=backup_done id={} tables={} rows={} bytes={}", id, dump.tables, dump.rows, size)
            prune()
            return true
        } catch (e: Exception) {
            log.error("event=backup_failed id={}", id, e)
            val reason = Scrub.text(e.message ?: e.javaClass.simpleName, 500)
            runCatching {
                jdbc.sql("UPDATE backup_dumps SET status = 'FAILED', error = :e, finished_at = now() WHERE id = :id").param("e", reason).param("id", id).update()
                alerts.raise("backup_failed", "A cópia de segurança falhou", "A cópia da base de dados do MotionMe falhou: ${reason.take(200)}. Volta a tentar dentro de 1 hora.", 12 * 60)
            }.onFailure { log.error("event=backup_failure_not_recorded id={}", id, it) }
            return false
        } finally {
            Files.deleteIfExists(file)
            Files.deleteIfExists(check)
        }
    }

    private fun write(raw: OutputStream): Dump {
        val version = flyway.ifAvailable?.info()?.current()?.version?.toString() ?: "?"
        dataSource.connection.use { c ->
            c.autoCommit = false
            c.transactionIsolation = Connection.TRANSACTION_REPEATABLE_READ
            c.isReadOnly = true
            try {
                // A role de runtime tem 30 s por query; uma tabela grande pode precisar de mais. So vale nesta transacao.
                c.createStatement().use { it.execute("SET LOCAL statement_timeout = '10min'") }
                val tables = tables(c)
                var rows = 0L
                GZIPOutputStream(raw).use { gz ->
                    fun line(s: String) = gz.write((s + "\n").toByteArray(Charsets.UTF_8))
                    line("-- MotionMe: copia de seguranca de ${Instant.now()} (schema V$version, ${tables.size} tabelas).")
                    line("-- ATENCAO: restaurar APAGA os dados atuais da base onde correr. Passos em memory/deploy-runbook.md.")
                    line("\\set ON_ERROR_STOP on")
                    line("BEGIN;")
                    // Desliga triggers e chaves estrangeiras SO nesta transacao (o ledger recusa TRUNCATE em uso normal).
                    line("SET LOCAL session_replication_role = replica;")
                    line("TRUNCATE TABLE " + tables.joinToString(", ") { "public.\"$it\"" } + ";")
                    val copy = c.unwrap(PGConnection::class.java).copyAPI
                    for (t in tables) {
                        val target = "public.\"$t\" (" + columns(c, t).joinToString(", ") { "\"$it\"" } + ")"
                        line("COPY $target FROM stdin;")
                        rows += copy.copyOut("COPY $target TO STDOUT", gz)
                        line("\\.")
                    }
                    line("COMMIT;")
                }
                return Dump(tables.size, rows)
            } finally {
                c.rollback()
            }
        }
    }

    private fun tables(c: Connection): List<String> = c.createStatement().use { st ->
        st.executeQuery("SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename").use { rs ->
            buildList { while (rs.next()) add(rs.getString(1)) }
        }
    } - SKIPPED

    /** Com a lista de colunas, uma copia antiga ainda entra num schema mais novo (colunas novas ficam com o valor por defeito). */
    private fun columns(c: Connection, table: String): List<String> =
        c.prepareStatement(
            """SELECT attname FROM pg_attribute WHERE attrelid = ('public.' || quote_ident(?))::regclass
               AND attnum > 0 AND NOT attisdropped AND attgenerated = '' ORDER BY attnum""",
        ).use { ps ->
            ps.setString(1, table)
            ps.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }

    /** Apaga do storage as copias fora do prazo, mas guarda SEMPRE as 3 mais recentes que correram bem. */
    fun prune() {
        val old = jdbc.sql(
            """SELECT id, storage_key FROM backup_dumps WHERE status = 'SUCCESS' AND deleted_at IS NULL
               AND started_at < now() - make_interval(days => :d)
               AND id NOT IN (SELECT id FROM backup_dumps WHERE status = 'SUCCESS' AND deleted_at IS NULL ORDER BY started_at DESC LIMIT 3)""",
        ).param("d", props.ops.backupKeepDays.coerceIn(7, 365)).query { rs, _ -> rs.getObject(1, UUID::class.java) to rs.getString(2) }.list()
        for ((id, key) in old) {
            try {
                storage.delete(key)
                jdbc.sql("UPDATE backup_dumps SET deleted_at = now() WHERE id = :id").param("id", id).update()
            } catch (e: Exception) {
                log.warn("event=backup_prune_failed id={} reason={}", id, e.javaClass.simpleName)
            }
        }
    }

    /** Link de 5 minutos para descarregar. Fica no log quem pediu qual (sem o email). */
    fun downloadUrl(id: UUID): String {
        val (key, name) = jdbc.sql("SELECT storage_key, file_name FROM backup_dumps WHERE id = :id AND status = 'SUCCESS' AND deleted_at IS NULL")
            .param("id", id).query { rs, _ -> rs.getString(1) to rs.getString(2) }.optional().orElseThrow { NotFoundException("Backup not found") }
        log.warn("event=backup_download_link id={}", id)
        return storage.presignGet(key, Duration.ofMinutes(5), name)
    }

    companion object {
        const val PREFIX = "ops/backups/"
        /** Fora da copia: historico do Flyway (o schema recria-se com as migracoes) e ruido que nao faz falta a ninguem. */
        private val SKIPPED = setOf("flyway_schema_history", "request_log", "rate_limits")
        private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC)

        private fun sha256(p: Path): String {
            val md = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(p).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
