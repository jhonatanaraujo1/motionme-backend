package com.motionme

import com.motionme.db.RuntimeRoleProvisioner
import org.junit.jupiter.api.Test
import org.springframework.dao.DataAccessException
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DbPrivilegesTest : IntegrationTestBase() {

    private fun denied(sql: String) {
        val e = runCatching { jdbc.sql(sql).update() }.exceptionOrNull()
        assertTrue(e is DataAccessException, "expected DB to refuse: $sql (got $e)")
        val msg = generateSequence(e as Throwable?) { it.cause }.mapNotNull { it.message }.joinToString(" | ")
        assertTrue(msg.contains("permission denied") || msg.contains("must be owner"), "unexpected failure for [$sql]: $msg")
    }

    @Test
    fun `app connects as the least-privilege role, not the owner`() {
        val me = jdbc.sql("SELECT current_user").query { rs, _ -> rs.getString(1) }.single()
        assertEquals(RUNTIME_USER, me)
        val flags = jdbc.sql(
            "SELECT rolsuper OR rolcreaterole OR rolcreatedb OR rolbypassrls FROM pg_roles WHERE rolname = current_user",
        ).query { rs, _ -> rs.getBoolean(1) }.single()
        assertEquals(false, flags)
    }

    @Test
    fun `runtime role cannot touch the schema or the append-only trigger`() {
        denied("DROP TRIGGER ledger_no_update_delete ON ledger_entries")
        denied("ALTER TABLE ledger_entries DISABLE TRIGGER ALL")
        denied("ALTER TABLE ledger_entries DROP CONSTRAINT ledger_idempotency_uq")
        denied("DROP TABLE ledger_entries")
        denied("CREATE TABLE evil (id int)")
        denied("DROP FUNCTION ledger_reject_mutation() CASCADE")
        denied("CREATE OR REPLACE FUNCTION ledger_reject_mutation() RETURNS trigger AS 'BEGIN RETURN NEW; END;' LANGUAGE plpgsql")
    }

    @Test
    fun `runtime role has no UPDATE, DELETE or TRUNCATE on the ledger even without the trigger`() {
        denied("UPDATE ledger_entries SET amount = amount")
        denied("DELETE FROM ledger_entries")
        denied("TRUNCATE ledger_entries")
    }

    @Test
    fun `runtime role cannot read migration history or write read-only catalog tables`() {
        denied("SELECT * FROM flyway_schema_history")
        denied("UPDATE coin_packages SET price_cents = 1")
        denied("INSERT INTO job_prices (job_type, coins, est_provider_cost_cents) VALUES ('MOTION_TRANSFER', 1, 0)")
        denied("DELETE FROM users")
    }

    @Test
    fun `defense in depth - even the owner is stopped by the append-only trigger`() {
        val u = newUser()
        ownerJdbc.sql(
            "INSERT INTO ledger_entries (user_id, kind, amount, balance_after, idempotency_key) VALUES (:u, 'ADJUSTMENT', 5, 5, :k)",
        ).param("u", u).param("k", "owner-$u").update()
        val e = runCatching { ownerJdbc.sql("UPDATE ledger_entries SET amount = 99 WHERE user_id = :u").param("u", u).update() }.exceptionOrNull()
        assertTrue(e?.message?.contains("append-only") == true, "owner UPDATE must hit the trigger: ${e?.message}")
    }

    @Test
    fun `every table has an explicit grants decision - new migrations cannot silently skip it`() {
        val tables = ownerJdbc.sql("SELECT tablename FROM pg_tables WHERE schemaname = 'public'")
            .query { rs, _ -> rs.getString(1) }.list().toSet() - "flyway_schema_history"
        val missing = tables - RuntimeRoleProvisioner.GRANTS.keys
        assertTrue(missing.isEmpty(), "Add these tables to RuntimeRoleProvisioner.GRANTS (or the app cannot use them): $missing")
    }
}
