package com.motionme.db

import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles
import org.springframework.stereotype.Component

/** Em producao a conexao com o banco precisa ser cifrada (credenciais e dados pessoais trafegam nela). */
@Component
class DbSslGuard(env: Environment) {
    init {
        if (env.acceptsProfiles(Profiles.of("prod"))) {
            val url = env.getProperty("spring.datasource.url").orEmpty()
            check(Regex("sslmode=(require|verify-ca|verify-full)").containsMatchIn(url)) {
                "DB_URL must include sslmode=require (or verify-full) in prod"
            }
        }
    }
}
