package com.motionme.controller

import com.motionme.dto.ChangePasswordRequest
import com.motionme.dto.DeleteAccountRequest
import com.motionme.dto.NotificationsRequest
import com.motionme.dto.ProfileResponse
import com.motionme.dto.UpdateProfileRequest
import com.motionme.service.AccountService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/api/v1/me")
class MeController(private val account: AccountService) {

    @GetMapping
    fun me(@AuthenticationPrincipal userId: UUID): ProfileResponse = account.profile(userId)

    @PutMapping
    fun update(@AuthenticationPrincipal userId: UUID, @Valid @RequestBody req: UpdateProfileRequest): ProfileResponse =
        account.update(userId, req.fullName!!, req.phone, req.nif, req.marketingOptIn == true)

    @PutMapping("/notifications")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun notifications(@AuthenticationPrincipal userId: UUID, @Valid @RequestBody req: NotificationsRequest) =
        account.setNotifyReady(userId, req.notifyReady ?: true)

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun password(@AuthenticationPrincipal userId: UUID, @Valid @RequestBody req: ChangePasswordRequest) =
        account.changePassword(userId, req.currentPassword!!, req.newPassword!!)

    @GetMapping("/export")
    fun export(@AuthenticationPrincipal userId: UUID): Map<String, Any?> = account.export(userId)

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@AuthenticationPrincipal userId: UUID, @Valid @RequestBody req: DeleteAccountRequest) =
        account.delete(userId, req.password!!)
}
