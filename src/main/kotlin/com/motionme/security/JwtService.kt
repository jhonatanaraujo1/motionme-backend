package com.motionme.security

import com.motionme.config.AppProperties
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant
import java.util.Date
import java.util.UUID
import javax.crypto.SecretKey

@Service
class JwtService(props: AppProperties) {
    private val ttl: Duration = Duration.ofMinutes(props.jwt.ttlMinutes)
    private val key: SecretKey = props.jwt.secret.toByteArray(Charsets.UTF_8).let {
        require(it.size >= 32) { "JWT_SECRET must have at least 32 bytes" }
        Keys.hmacShaKeyFor(it)
    }

    fun issue(userId: UUID): String {
        val now = Instant.now()
        return Jwts.builder()
            .subject(userId.toString())
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(ttl)))
            .signWith(key)
            .compact()
    }

    /** Returns the user id, or null for any invalid/expired token. */
    fun parse(token: String): UUID? = try {
        UUID.fromString(Jwts.parser().verifyWith(key).build().parseSignedClaims(token).payload.subject)
    } catch (e: Exception) {
        null
    }
}
