package com.motionme.security

import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles
import org.springframework.stereotype.Component

/**
 * SO DESENVOLVIMENTO: sem envio de email, o registo local ficaria preso na confirmacao. Com AUTH_AUTO_VERIFY_EMAIL=true
 * a conta nasce verificada. E uma falha de seguranca em producao (qualquer um registaria o email de outra pessoa),
 * por isso o arranque RECUSA a flag fora dos perfis `local`/`test`, em vez de a ignorar em silencio.
 */
@Component
class DevAuthPolicy(env: Environment) {
    val autoVerifyEmail: Boolean = env.getProperty("app.dev.auto-verify-email", Boolean::class.java, false)

    init {
        if (autoVerifyEmail) {
            check(env.acceptsProfiles(Profiles.of("local", "test"))) {
                "AUTH_AUTO_VERIFY_EMAIL=true is only allowed with the 'local' or 'test' profile. Remove it from this environment."
            }
        }
    }
}
