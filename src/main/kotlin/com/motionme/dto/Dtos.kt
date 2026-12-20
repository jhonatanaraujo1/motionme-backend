package com.motionme.dto

import com.motionme.domain.JobType
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID

data class RegisterRequest(
    @field:NotBlank @field:Email @field:Size(max = 254) val email: String?,
    // bcrypt ignora bytes alem de 72: limitar evita senha "truncada" silenciosamente
    @field:NotBlank @field:Size(min = 12, max = 72) val password: String?,
    @field:NotBlank @field:Size(max = 120) val fullName: String?,
    @field:Size(max = 20) val phone: String? = null,
    @field:Size(max = 12) val nif: String? = null,
    /** Aceite dos Termos e da Politica de Privacidade (obrigatorio). */
    @field:NotNull @field:jakarta.validation.constraints.AssertTrue val acceptTerms: Boolean? = null,
    /** Declaracao de maioridade (ADR-020: sem gate de idade, so declaracao). */
    @field:NotNull @field:jakarta.validation.constraints.AssertTrue val adultDeclared: Boolean? = null,
    /** Marketing: opt-in separado, desmarcado por defeito. */
    val marketingOptIn: Boolean? = null,
)

data class LoginRequest(
    @field:NotBlank @field:Size(max = 254) val email: String?,
    @field:NotBlank @field:Size(max = 72) val password: String?,
)

data class TokenResponse(val token: String, val refreshToken: String, val expiresInSeconds: Long)

data class RefreshRequest(@field:NotBlank @field:Size(max = 100) val refreshToken: String?)

data class ConsentRequest(@field:NotBlank @field:Size(max = 20) val version: String?)

/** withdrawalWaiver: renuncia expressa ao direito de livre resolucao (14 dias) por o conteudo digital ser fornecido de imediato. */
data class CheckoutRequest(
    @field:NotBlank @field:Size(max = 32) val packageCode: String?,
    val withdrawalWaiver: Boolean? = null,
)

data class CheckoutResponse(val url: String)

data class CreateGenerationRequest(
    @field:NotNull val type: JobType?,
    @field:NotNull val photoAssetId: UUID?,
    val referenceVideoAssetId: UUID?,
    val templateId: UUID?,
    @field:Size(max = 500) val sceneryPrompt: String?,
    @field:Size(max = 2000) val script: String?,
    /** Pessoa do video do trend a substituir (so CHARACTER_REPLACE). Par 1: leva a foto de [photoAssetId]. */
    val targetPersonId: UUID? = null,
    /** Outras pessoas do mesmo video, cada uma com a sua foto (so CHARACTER_REPLACE; a dupla tem 2 fotos). */
    @field:Size(max = 3) @field:jakarta.validation.Valid val morePeople: List<PersonPhotoRequest>? = null,
)

data class PersonPhotoRequest(@field:NotNull val personId: UUID?, @field:NotNull val photoAssetId: UUID?)

data class CreatePreviewRequest(
    @field:NotNull val photoAssetId: UUID?,
    @field:NotNull val templateId: UUID?,
)

data class WalletResponse(val balance: Long)

data class VerifyEmailRequest(@field:NotBlank @field:Size(max = 100) val token: String?)

data class ResendVerificationRequest(@field:NotBlank @field:Email @field:Size(max = 254) val email: String?)

/** Resposta UNICA do cadastro/reenvio: igual exista o e-mail ou nao (anti-enumeracao). */
data class MessageResponse(val message: String)

/** autoVerified so e true em dev local (AUTH_AUTO_VERIFY_EMAIL): o ecra salta o passo "confirme o email". Em producao e sempre false. */
data class RegisterResponse(val message: String, val autoVerified: Boolean = false)

// --- Conta, perfil e recuperacao de senha ---------------------------------------------------------------------------

data class ForgotPasswordRequest(@field:NotBlank @field:Email @field:Size(max = 254) val email: String?)

data class ResetPasswordRequest(
    @field:NotBlank @field:Email @field:Size(max = 254) val email: String?,
    @field:NotBlank @field:jakarta.validation.constraints.Pattern(regexp = "^[0-9]{6}$") val code: String?,
    @field:NotBlank @field:Size(min = 12, max = 72) val newPassword: String?,
)

data class UpdateProfileRequest(
    @field:NotBlank @field:Size(max = 120) val fullName: String?,
    @field:Size(max = 20) val phone: String?,
    @field:Size(max = 12) val nif: String?,
    val marketingOptIn: Boolean? = null,
)

data class NotificationsRequest(val notifyReady: Boolean? = null)

data class ChangePasswordRequest(
    @field:NotBlank @field:Size(max = 72) val currentPassword: String?,
    @field:NotBlank @field:Size(min = 12, max = 72) val newPassword: String?,
)

data class DeleteAccountRequest(@field:NotBlank @field:Size(max = 72) val password: String?)

data class ProfileResponse(
    val email: String,
    val fullName: String?,
    val phone: String?,
    val nif: String?,
    val marketingOptIn: Boolean,
    val emailVerified: Boolean,
    val createdAt: java.time.Instant,
    val notifyReady: Boolean = true,
)
