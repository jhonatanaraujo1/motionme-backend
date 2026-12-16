package com.motionme.service

import com.motionme.exception.AccountBlockedException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import java.util.UUID

/** Bloqueio de risco: quem tem `blocked_at` nao compra nem gera. Desbloqueio = decisao humana (SQL/painel futuro). */
@Component
class AccountGuard(private val jdbc: JdbcClient) {
    fun requireNotBlocked(userId: UUID) {
        val blocked = jdbc.sql("SELECT blocked_at IS NOT NULL OR deleted_at IS NOT NULL FROM users WHERE id = :u").param("u", userId)
            .query { rs, _ -> rs.getBoolean(1) }.optional().orElse(false)
        if (blocked) throw AccountBlockedException()
    }

    fun block(userId: UUID) {
        jdbc.sql("UPDATE users SET blocked_at = COALESCE(blocked_at, now()) WHERE id = :u").param("u", userId).update()
    }
}
