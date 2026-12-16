package com.motionme.controller

import com.motionme.dto.ConsentRequest
import com.motionme.service.ConsentService
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class ConsentStatus(val version: String, val text: String, val accepted: Boolean)

@RestController
@RequestMapping("/api/v1/consent")
class ConsentController(private val consent: ConsentService, private val clientIp: com.motionme.security.ClientIp) {

    @GetMapping
    fun status(@AuthenticationPrincipal userId: UUID) =
        ConsentStatus(consent.currentVersion, consent.currentText, consent.hasAccepted(userId))

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun accept(@AuthenticationPrincipal userId: UUID, @Valid @RequestBody req: ConsentRequest, http: HttpServletRequest) {
        consent.accept(userId, req.version!!, clientIp.of(http))
    }
}
