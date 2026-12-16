package com.motionme.db

import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component

/**
 * Falha o boot se a aplicacao estiver conectada com mais privilegio do que deve (ex.: DB_APP_USER apontando para a
 * role dona/superuser por engano). Garante a separacao de privilegios em TODOS os ambientes, nao so em producao.
 */
@Component
class DbPrivilegeGuard(private val jdbc: JdbcClient) : ApplicationRunner {
    override fun run(args: ApplicationArguments) {
        val problems = jdbc.sql(
            """SELECT concat_ws(', ',
                 CASE WHEN r.rolsuper THEN 'superuser' END,
                 CASE WHEN r.rolcreaterole THEN 'createrole' END,
                 CASE WHEN r.rolcreatedb THEN 'createdb' END,
                 CASE WHEN r.rolbypassrls THEN 'bypassrls' END,
                 CASE WHEN has_schema_privilege(current_user, 'public', 'CREATE') THEN 'CREATE on schema public' END,
                 CASE WHEN has_table_privilege(current_user, 'ledger_entries', 'UPDATE')
                        OR has_table_privilege(current_user, 'ledger_entries', 'DELETE')
                        OR has_table_privilege(current_user, 'ledger_entries', 'TRUNCATE') THEN 'mutates ledger_entries' END,
                 CASE WHEN EXISTS (SELECT 1 FROM pg_tables WHERE schemaname = 'public' AND tableowner = current_user)
                      THEN 'owns tables' END)
               FROM pg_roles r WHERE r.rolname = current_user""",
        ).query { rs, _ -> rs.getString(1) }.single()
        check(problems.isNullOrEmpty()) {
            "Runtime DB role is over-privileged ($problems). Use DB_APP_USER (least privilege), not the owner role DB_USER."
        }
    }
}
