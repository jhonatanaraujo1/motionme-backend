package com.motionme.db

import org.flywaydb.core.api.callback.Callback
import org.flywaydb.core.api.callback.Context
import org.flywaydb.core.api.callback.Event
import org.slf4j.LoggerFactory
import org.springframework.core.env.Environment
import org.springframework.stereotype.Component

/**
 * Separacao de privilegios no banco. O Flyway roda com a role DONA do schema (DB_USER); a aplicacao roda com a role
 * de RUNTIME (DB_APP_USER), que so tem DML minimo por tabela. Assim, uma SQL injection ou bug na app nao consegue
 * DROP/ALTER nem desligar o trigger append-only do ledger, nem dar UPDATE/DELETE em ledger_entries.
 *
 * Roda apos cada migrate (idempotente): cria/atualiza a role (rotacao de senha = trocar a env e subir), revoga tudo e
 * concede so o necessario. Tabela nova SEM entrada em [GRANTS] fica inacessivel ao runtime (negado por padrao), e o
 * teste DbPrivilegesTest quebra o CI se alguem esquecer de declarar.
 */
@Component
class RuntimeRoleProvisioner(private val env: Environment) : Callback {
    private val log = LoggerFactory.getLogger(javaClass)

    companion object {
        /** Privilegios minimos do runtime por tabela. Ledger: so SELECT/INSERT (nunca UPDATE/DELETE/TRUNCATE). */
        val GRANTS: Map<String, String> = mapOf(
            "users" to "SELECT, INSERT, UPDATE",
            "wallets" to "SELECT, INSERT, UPDATE",
            "ledger_entries" to "SELECT, INSERT",
            "coin_packages" to "SELECT",
            "payments" to "SELECT, INSERT, UPDATE",
            "consents" to "SELECT, INSERT",
            "assets" to "SELECT, INSERT, UPDATE",
            "job_prices" to "SELECT",
            "generation_jobs" to "SELECT, INSERT, UPDATE",
            "templates" to "SELECT",
            "template_people" to "SELECT",
            "job_person_photos" to "SELECT, INSERT",
            "email_verification_tokens" to "SELECT, INSERT, UPDATE",
            "password_reset_codes" to "SELECT, INSERT, UPDATE, DELETE",
            "refresh_tokens" to "SELECT, INSERT, UPDATE, DELETE",
            "ops_alerts" to "SELECT, INSERT, UPDATE",
            "rate_limits" to "SELECT, INSERT, UPDATE, DELETE",
            // Ops: DELETE so onde ha limpeza por prazo. O historico de custos, saldos e alertas nao se apaga.
            "provider_balances" to "SELECT, INSERT",
            "provider_costs" to "SELECT, INSERT, UPDATE",
            "request_log" to "SELECT, INSERT, DELETE",
            "app_errors" to "SELECT, INSERT, UPDATE, DELETE",
            "app_error_days" to "SELECT, INSERT, UPDATE",
            "email_log" to "SELECT, INSERT, DELETE",
            "ops_alert_events" to "SELECT, INSERT",
            "backup_dumps" to "SELECT, INSERT, UPDATE",
        )
        private val NAME = Regex("^[a-z_][a-z0-9_]{2,40}$")
    }

    override fun supports(event: Event, context: Context?) = event == Event.AFTER_MIGRATE
    override fun canHandleInTransaction(event: Event, context: Context?) = true
    override fun getCallbackName() = "runtimeRoleProvisioner"

    override fun handle(event: Event, context: Context) {
        val role = env.getProperty("spring.datasource.username").orEmpty()
        val password = env.getProperty("spring.datasource.password").orEmpty()
        val owner = env.getProperty("spring.flyway.user").orEmpty()
        check(NAME.matches(role)) { "DB_APP_USER must match ${NAME.pattern}" }
        check(password.length >= 16) { "DB_APP_PASSWORD must have at least 16 characters" }
        check(role != owner) { "DB_APP_USER must differ from DB_USER (owner/migration role)" }

        // A conexao pertence ao Flyway (e a role dona): NAO fechar.
        val conn = context.connection

        fun scalar(sql: String, vararg params: String): String? =
            conn.prepareStatement(sql).use { ps ->
                params.forEachIndexed { i, v -> ps.setString(i + 1, v) }
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            }

        fun run(sql: String) = conn.createStatement().use { it.execute(sql) }

        // CREATE/ALTER ROLE nao aceitam bind: o servidor monta o SQL com format(%I / %L), sem concatenar string aqui.
        val roleExists = scalar("SELECT 1 FROM pg_roles WHERE rolname = ?", role) != null
        val verb = if (roleExists) "ALTER" else "CREATE"
        run(
            scalar(
                "SELECT format('$verb ROLE %I WITH LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS NOINHERIT', ?::text, ?::text)",
                role, password,
            )!!,
        )
        // Limites de defesa em profundidade (API4): query presa ou transacao ociosa nao seguram conexao/locks.
        run("ALTER ROLE $role SET statement_timeout = '30s'")
        run("ALTER ROLE $role SET idle_in_transaction_session_timeout = '60s'")

        val db = scalar("SELECT quote_ident(current_database())")!!
        run("GRANT CONNECT ON DATABASE $db TO $role")
        run("REVOKE CREATE ON SCHEMA public FROM PUBLIC")
        run("REVOKE ALL ON SCHEMA public FROM $role")
        run("GRANT USAGE ON SCHEMA public TO $role")
        // Negado por padrao: zera tudo e concede tabela a tabela.
        run("REVOKE ALL ON ALL TABLES IN SCHEMA public FROM $role")
        run("REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM $role")

        val existing = conn.createStatement().use { st ->
            st.executeQuery("SELECT tablename FROM pg_tables WHERE schemaname = 'public'").use { rs ->
                buildList { while (rs.next()) add(rs.getString(1)) }
            }
        }.toSet()
        GRANTS.forEach { (table, privileges) -> if (table in existing) run("GRANT $privileges ON TABLE public.$table TO $role") }
        val ungranted = existing - GRANTS.keys - "flyway_schema_history"
        if (ungranted.isNotEmpty()) log.warn("Tables without runtime grants (inaccessible to the app role): {}", ungranted)
        log.info("Runtime DB role '{}' provisioned with least-privilege grants on {} tables", role, GRANTS.keys.intersect(existing).size)
    }
}
