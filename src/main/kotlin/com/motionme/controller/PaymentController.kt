package com.motionme.controller

import com.motionme.dto.CheckoutRequest
import com.motionme.dto.CheckoutResponse
import com.motionme.service.CoinPackage
import com.motionme.service.PaymentService
import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1")
class PaymentController(private val payments: PaymentService) {

    @GetMapping("/coin-packages")
    fun packages(): List<CoinPackage> = payments.packages()

    @GetMapping("/payments")
    fun history(@AuthenticationPrincipal userId: UUID, @org.springframework.web.bind.annotation.RequestParam(defaultValue = "50") limit: Int) =
        payments.history(userId, limit)

    @PostMapping("/payments/checkout")
    fun checkout(@AuthenticationPrincipal userId: UUID, @Valid @RequestBody req: CheckoutRequest) =
        CheckoutResponse(payments.createCheckout(userId, req.packageCode!!, req.withdrawalWaiver == true))
}
