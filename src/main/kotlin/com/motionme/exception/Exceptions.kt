package com.motionme.exception

import org.springframework.http.HttpStatus

open class ApiException(val status: HttpStatus, val code: String, message: String) : RuntimeException(message)

/** `code` estavel e legivel por maquina: o front mapeia mensagens por ele, nunca pelo texto em ingles. */
class BadRequestException(message: String, code: String = "BAD_REQUEST") : ApiException(HttpStatus.BAD_REQUEST, code, message)
class NotFoundException(message: String) : ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message)
class ConflictException(message: String) : ApiException(HttpStatus.CONFLICT, "CONFLICT", message)
class UnauthorizedException(message: String) : ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", message)
class ConsentRequiredException(version: String) :
    ApiException(HttpStatus.FORBIDDEN, "CONSENT_REQUIRED", "Consent $version must be accepted before generating videos")
class ExternalServiceException(message: String) : ApiException(HttpStatus.BAD_GATEWAY, "EXTERNAL_SERVICE_ERROR", message)
class IdempotencyConflictException(key: String) :
    ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "Idempotency key '$key' was already used with a different operation")
class InsufficientCoinsException(val balance: Long, val required: Long) :
    ApiException(HttpStatus.PAYMENT_REQUIRED, "INSUFFICIENT_COINS", "Need $required coins, balance is $balance")
class PayloadTooLargeException(message: String) : ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "PAYLOAD_TOO_LARGE", message)
class TooManyRequestsException(message: String = "Too many requests, try again later") :
    ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", message)
class EmailNotVerifiedException :
    ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", "E-mail not verified. Check your inbox or request a new link.")

/** Conta bloqueada para compras/geracoes ate revisao humana (ex.: chargeback com moedas ja gastas). */
class AccountBlockedException : ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED", "Account is under review")
