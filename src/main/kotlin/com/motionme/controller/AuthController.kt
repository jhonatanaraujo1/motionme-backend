package com.motionme.controller

import com.motionme.dto.ForgotPasswordRequest
import com.motionme.dto.ResetPasswordRequest
import com.motionme.service.PtValidators
import com.motionme.service.RegistrationProfile
import com.motionme.dto.LoginRequest
import com.motionme.dto.MessageResponse
import com.motionme.dto.RefreshRequest
import com.motionme.dto.RegisterRequest
import com.motionme.dto.RegisterResponse
import com.motionme.dto.ResendVerificationRequest
import com.motionme.dto.TokenResponse
import com.motionme.dto.VerifyEmailRequest
import com.motionme.config.AppProperties
import com.motionme.service.AuthService
import com.motionme.service.RefreshTokenService
import com.motionme.service.Session
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(
    private val auth: AuthService,
    private val sessions: RefreshTokenService,
    props: AppProperties,
) {
    private val accessTtlSeconds = props.jwt.ttlMinutes * 60
    private fun Session.body() = TokenResponse(accessToken, refreshToken, accessTtlSeconds)

    private val checkInbox = MessageResponse("If the address can be registered, a confirmation e-mail is on its way.")

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun register(@Valid @RequestBody req: RegisterRequest): RegisterResponse {
        val profile = RegistrationProfile(
            fullName = PtValidators.fullName(req.fullName),
            phone = PtValidators.phone(req.phone),
            nif = PtValidators.nif(req.nif),
            marketing = req.marketingOptIn == true,
        )
        val autoVerified = auth.register(req.email!!, req.password!!, profile)
        return RegisterResponse(checkInbox.message, autoVerified)
    }

    /** Esqueci a senha: resposta uniforme, exista o email ou nao. */
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun forgot(@Valid @RequestBody req: ForgotPasswordRequest): MessageResponse {
        auth.forgotPassword(req.email!!)
        return MessageResponse("If the address has an account, a code is on its way.")
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun reset(@Valid @RequestBody req: ResetPasswordRequest) = auth.resetPassword(req.email!!, req.code!!, req.newPassword!!)

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun resend(@Valid @RequestBody req: ResendVerificationRequest): MessageResponse {
        auth.resendVerification(req.email!!)
        return checkInbox
    }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun verify(@Valid @RequestBody req: VerifyEmailRequest) = auth.verifyEmail(req.token!!)

    @PostMapping("/login")
    fun login(@Valid @RequestBody req: LoginRequest) = auth.login(req.email!!, req.password!!).body()

    /** Rotacao: o refresh token enviado e consumido e um novo e devolvido. Reuso de token consumido revoga a sessao. */
    @PostMapping("/refresh")
    fun refresh(@Valid @RequestBody req: RefreshRequest) = sessions.rotate(req.refreshToken!!).body()

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun logout(@Valid @RequestBody req: RefreshRequest) = sessions.revoke(req.refreshToken!!)
}
