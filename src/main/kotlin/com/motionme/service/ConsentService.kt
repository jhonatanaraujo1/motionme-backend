package com.motionme.service

import com.motionme.config.AppProperties
import com.motionme.exception.BadRequestException
import com.motionme.exception.ConsentRequiredException
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Service
class ConsentService(private val jdbc: JdbcClient, private val props: AppProperties) {
    val currentVersion: String = props.consent.currentVersion

    val currentText: String =
        ClassPathResource("consent/$currentVersion.pt-PT.txt").inputStream.use { String(it.readAllBytes(), Charsets.UTF_8) }

    fun hasAccepted(userId: UUID): Boolean =
        jdbc.sql("SELECT count(*) FROM consents WHERE user_id = :u AND version = :v")
            .param("u", userId).param("v", currentVersion).query { rs, _ -> rs.getLong(1) }.single() > 0

    fun requireAccepted(userId: UUID) {
        if (!hasAccepted(userId)) throw ConsentRequiredException(currentVersion)
    }

    fun accept(userId: UUID, version: String, clientIp: String) {
        if (version != currentVersion) throw BadRequestException("Consent version must be $currentVersion")
        jdbc.sql(
            "INSERT INTO consents (user_id, version, ip_hash) VALUES (:u, :v, :h) ON CONFLICT (user_id, version) DO NOTHING",
        ).param("u", userId).param("v", version).param("h", hmac(clientIp)).update()
    }

    // Subchave derivada (HMAC(jwtSecret, rotulo)): o segredo do JWT nao e reutilizado direto para outro fim.
    private val subKey: ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(props.jwt.secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        doFinal("consent-ip-hash-v1".toByteArray(Charsets.UTF_8))
    }

    // IP nunca e gravado em claro: HMAC com chave da aplicacao (prova de aceite sem PII reversivel).
    private fun hmac(value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(subKey, "HmacSHA256"))
        return mac.doFinal(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
