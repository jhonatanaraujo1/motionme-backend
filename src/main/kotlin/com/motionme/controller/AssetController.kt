package com.motionme.controller

import com.motionme.domain.AssetKind
import com.motionme.service.AssetService
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import java.util.UUID

@RestController
@RequestMapping("/api/v1/assets")
class AssetController(private val assets: AssetService) {

    @PostMapping(consumes = ["multipart/form-data"])
    @ResponseStatus(HttpStatus.CREATED)
    fun upload(
        @AuthenticationPrincipal userId: UUID,
        @RequestParam kind: AssetKind,
        @RequestParam file: MultipartFile,
    ) = assets.upload(userId, kind, file)
}
