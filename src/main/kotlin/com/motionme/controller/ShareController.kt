package com.motionme.controller

import com.motionme.security.ClientIp
import com.motionme.service.PublicVideo
import com.motionme.service.ShareLink
import com.motionme.service.ShareService
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1")
class ShareController(private val share: ShareService, private val clientIp: ClientIp) {
    @PostMapping("/generations/{id}/share")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@AuthenticationPrincipal userId: UUID, @PathVariable id: UUID): ShareLink = share.create(userId, id)

    @DeleteMapping("/generations/{id}/share")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun revoke(@AuthenticationPrincipal userId: UUID, @PathVariable id: UUID) = share.revoke(userId, id)

    /** Publico (sem login): quem tem o link ve o video. */
    @GetMapping("/public/share/{token}")
    fun open(@PathVariable token: String, http: HttpServletRequest): PublicVideo = share.open(token, clientIp.of(http))
}
