package com.motionme.ops

import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class BackupStarted(val id: UUID)
data class BackupLink(val url: String)

/**
 * API do Ops Console. Protegida pelo OpsAuthFilter (OPS_API_SECRET). So le, com uma excecao: mandar fazer uma copia de
 * seguranca. Nada aqui mexe em dinheiro, moedas, contas ou anuncios.
 */
@RestController
@RequestMapping("/api/v1/ops")
class OpsController(private val reports: OpsReports, private val costs: VideoCosts, private val fal: FalAccountWatcher, private val backups: BackupService) {

    @GetMapping("/overview")
    fun overview(): ResponseEntity<Overview> { fal.refreshBalance(); return fresh(reports.overview()) }

    @GetMapping("/fal")
    fun fal(): ResponseEntity<FalReport> { fal.refreshBalance(); return fresh(reports.falReport()) }

    /** Custo real, previsto e o que sobrou, video a video. Vai buscar primeiro o que o fal ja fechou. */
    @GetMapping("/video-costs")
    fun videoCosts(@RequestParam(defaultValue = "90") days: Int, @RequestParam(defaultValue = "1000") limit: Int): ResponseEntity<VideoCostReport> {
        fal.catchUp()
        return fresh(costs.report(days.coerceIn(1, 3650), limit.coerceIn(1, 5000)))
    }

    /** Leve: e o que fica sempre a vista no topo do painel. */
    @GetMapping("/fal/balance")
    fun balance(): ResponseEntity<FalAccountView> { fal.refreshBalance(); return fresh(fal.view()) }

    @GetMapping("/accounts")
    fun accounts(@RequestParam(defaultValue = "all") filter: String, @RequestParam(defaultValue = "100") limit: Int) =
        fresh(reports.accountsReport(filter, limit.coerceIn(1, 500)))

    @GetMapping("/generators")
    fun generators(@RequestParam(defaultValue = "30") days: Int, @RequestParam(defaultValue = "20") limit: Int) =
        fresh(reports.generators(days.coerceIn(1, 365), limit.coerceIn(1, 100)))

    @GetMapping("/traffic")
    fun traffic(@RequestParam(defaultValue = "24") hours: Int) = fresh(reports.traffic(hours.coerceIn(1, 24 * 30)))

    @GetMapping("/errors")
    fun errors() = fresh(reports.errors())

    @GetMapping("/emails")
    fun emails() = fresh(reports.emails())

    @GetMapping("/backups")
    fun backups() = fresh(reports.backups())

    @PostMapping("/backups")
    fun startBackup(auth: Authentication): ResponseEntity<BackupStarted> =
        ResponseEntity.status(HttpStatus.ACCEPTED).body(BackupStarted(backups.startManual(auth.name)))

    @GetMapping("/backups/{id}/download")
    fun download(@PathVariable id: UUID) = fresh(BackupLink(backups.downloadUrl(id)))

    private fun <T : Any> fresh(body: T): ResponseEntity<T> = ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body)
}
