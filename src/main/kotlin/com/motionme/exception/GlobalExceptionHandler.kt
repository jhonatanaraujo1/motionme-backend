package com.motionme.exception

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.ErrorResponse
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException

@RestControllerAdvice
class GlobalExceptionHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(ApiException::class)
    fun api(e: ApiException): ResponseEntity<ProblemDetail> = respond(e.status, e.code, e.message ?: e.code)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun validation(e: MethodArgumentNotValidException): ResponseEntity<ProblemDetail> {
        val fields = e.bindingResult.fieldErrors.associate { it.field to (it.defaultMessage ?: "invalid") }
        val body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid request")
        body.setProperty("code", "VALIDATION_ERROR")
        body.setProperty("fields", fields)
        return ResponseEntity.badRequest().body(body)
    }

    @ExceptionHandler(HttpMessageNotReadableException::class, MethodArgumentTypeMismatchException::class)
    fun unreadable(e: Exception): ResponseEntity<ProblemDetail> = respond(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Malformed request")

    @ExceptionHandler(Exception::class)
    fun unexpected(e: Exception): ResponseEntity<ProblemDetail> {
        // Erros de cliente do Spring MVC (405, 415, 404, 413, parametro ausente...) mantem o status correto,
        // em vez de virar 500 e poluir alertas.
        if (e is ErrorResponse) {
            val body = e.body
            body.setProperty("code", "HTTP_" + e.statusCode.value())
            return ResponseEntity.status(e.statusCode).headers(e.headers).body(body)
        }
        log.error("Unhandled exception", e)
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Unexpected error")
    }

    private fun respond(status: HttpStatus, code: String, detail: String): ResponseEntity<ProblemDetail> {
        val body = ProblemDetail.forStatusAndDetail(status, detail)
        body.setProperty("code", code)
        return ResponseEntity.status(status).body(body)
    }
}
