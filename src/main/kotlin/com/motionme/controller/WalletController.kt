package com.motionme.controller

import com.motionme.domain.LedgerEntry
import com.motionme.dto.WalletResponse
import com.motionme.service.LedgerService
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/wallet")
class WalletController(private val ledger: LedgerService) {

    @GetMapping
    fun wallet(@AuthenticationPrincipal userId: UUID) = WalletResponse(ledger.balance(userId))

    @GetMapping("/ledger")
    fun history(@AuthenticationPrincipal userId: UUID, @RequestParam(defaultValue = "50") limit: Int): List<LedgerEntry> =
        ledger.history(userId, limit)
}
