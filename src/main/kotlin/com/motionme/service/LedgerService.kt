package com.motionme.service

import com.motionme.domain.LedgerEntry
import com.motionme.domain.LedgerKind
import com.motionme.domain.LedgerResult
import com.motionme.exception.IdempotencyConflictException
import com.motionme.exception.InsufficientCoinsException
import com.motionme.exception.NotFoundException
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.sql.ResultSet
import java.util.UUID

/**
 * Unica porta de entrada para mexer no saldo. Garantias:
 *  - atomicidade: wallet + entrada de ledger na mesma transacao;
 *  - sem saldo negativo: linha da wallet travada (FOR UPDATE) e CHECK balance >= 0 no banco;
 *  - idempotencia: idempotency_key unica; repetir a mesma operacao devolve a entrada original;
 *  - imutabilidade: triggers no banco bloqueiam UPDATE/DELETE/TRUNCATE em ledger_entries.
 */
@Service
class LedgerService(private val jdbc: JdbcClient) {

    @Transactional
    fun credit(
        userId: UUID,
        kind: LedgerKind,
        amount: Long,
        idempotencyKey: String,
        refType: String? = null,
        refId: String? = null,
    ): LedgerResult {
        require(amount > 0) { "credit amount must be positive" }
        // ADJUSTMENT positivo nao existe na app: credito manual e acto humano (role dona), e o banco recusa-o ao runtime.
        require(kind == LedgerKind.PURCHASE || kind == LedgerKind.REFUND) { "invalid credit kind $kind" }
        return apply(userId, kind, amount, idempotencyKey, refType, refId)
    }

    @Transactional
    fun debit(
        userId: UUID,
        amount: Long,
        idempotencyKey: String,
        refType: String? = null,
        refId: String? = null,
    ): LedgerResult {
        require(amount > 0) { "debit amount must be positive" }
        return apply(userId, LedgerKind.DEBIT, -amount, idempotencyKey, refType, refId)
    }

    /**
     * Retira ate `maxAmount` moedas (reembolso/chargeback) como ADJUSTMENT negativo, sem nunca deixar o saldo < 0.
     * Devolve quantas moedas foram retiradas (0 se o utilizador ja gastou tudo). Idempotente pela chave.
     */
    @Transactional
    fun clawback(userId: UUID, maxAmount: Long, idempotencyKey: String, refType: String?, refId: String?): Long {
        require(maxAmount > 0) { "clawback amount must be positive" }
        findByKey(idempotencyKey)?.let { return -it.amount }
        val balance = jdbc.sql("SELECT balance FROM wallets WHERE user_id = :u FOR UPDATE")
            .param("u", userId).query { rs, _ -> rs.getLong(1) }.optional().orElseThrow { NotFoundException("Wallet not found") }
        val take = minOf(balance, maxAmount)
        if (take == 0L) return 0
        apply(userId, LedgerKind.ADJUSTMENT, -take, idempotencyKey, refType, refId)
        return take
    }

    @Transactional(readOnly = true)
    fun balance(userId: UUID): Long =
        jdbc.sql("SELECT balance FROM wallets WHERE user_id = :u").param("u", userId)
            .query { rs, _ -> rs.getLong(1) }.optional()
            .orElseThrow { NotFoundException("Wallet not found") }

    @Transactional(readOnly = true)
    fun history(userId: UUID, limit: Int): List<LedgerEntry> =
        jdbc.sql(
            "SELECT * FROM ledger_entries WHERE user_id = :u ORDER BY created_at DESC, id LIMIT :l",
        ).param("u", userId).param("l", limit.coerceIn(1, 100)).query { rs, _ -> map(rs) }.list()

    private fun apply(
        userId: UUID,
        kind: LedgerKind,
        signedAmount: Long,
        key: String,
        refType: String?,
        refId: String?,
    ): LedgerResult {
        // 1) trava a wallet: serializa operacoes concorrentes do mesmo usuario (inclui mesma chave).
        val balance = jdbc.sql("SELECT balance FROM wallets WHERE user_id = :u FOR UPDATE")
            .param("u", userId).query { rs, _ -> rs.getLong(1) }.optional()
            .orElseThrow { NotFoundException("Wallet not found") }

        // 2) replay idempotente (depois do lock, para nao correr com a mesma chave).
        findByKey(key)?.let { existing ->
            if (existing.userId != userId || existing.kind != kind || existing.amount != signedAmount) {
                throw IdempotencyConflictException(key)
            }
            return LedgerResult(existing, replayed = true)
        }

        val newBalance = balance + signedAmount
        if (newBalance < 0) throw InsufficientCoinsException(balance, -signedAmount)

        val id = UUID.randomUUID()
        jdbc.sql(
            """INSERT INTO ledger_entries (id, user_id, kind, amount, balance_after, idempotency_key, ref_type, ref_id)
               VALUES (:id, :u, :k, :a, :b, :key, :rt, :ri)""",
        ).param("id", id).param("u", userId).param("k", kind.name).param("a", signedAmount)
            .param("b", newBalance).param("key", key).param("rt", refType).param("ri", refId).update()
        jdbc.sql("UPDATE wallets SET balance = :b, updated_at = now() WHERE user_id = :u")
            .param("b", newBalance).param("u", userId).update()

        return LedgerResult(findByKey(key)!!, replayed = false)
    }

    private fun findByKey(key: String): LedgerEntry? =
        jdbc.sql("SELECT * FROM ledger_entries WHERE idempotency_key = :k").param("k", key)
            .query { rs, _ -> map(rs) }.optional().orElse(null)

    private fun map(rs: ResultSet) = LedgerEntry(
        id = rs.getObject("id", UUID::class.java),
        userId = rs.getObject("user_id", UUID::class.java),
        kind = LedgerKind.valueOf(rs.getString("kind")),
        amount = rs.getLong("amount"),
        balanceAfter = rs.getLong("balance_after"),
        idempotencyKey = rs.getString("idempotency_key"),
        refType = rs.getString("ref_type"),
        refId = rs.getString("ref_id"),
        createdAt = rs.getTimestamp("created_at").toInstant(),
    )
}
