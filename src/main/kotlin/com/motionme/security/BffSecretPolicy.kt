package com.motionme.security

import com.motionme.config.AppProperties
import org.springframework.core.env.Environment
import org.springframework.core.env.Profiles
import org.springframework.stereotype.Component

/**
 * Em producao o backend esta atras de Vercel e Railway: sem o segredo partilhado do BFF o IP do cliente nao e
 * verificavel e TODOS os visitantes caem no mesmo contador de limite (10 pedidos de auth por minuto para o site
 * inteiro = lancamento bloqueado). O arranque recusa essa configuracao em vez de a aceitar em silencio.
 */
@Component
class BffSecretPolicy(env: Environment, props: AppProperties) {
    init {
        verify(env, props.bffSharedSecret)
    }

    companion object {
        const val MIN_LENGTH = 32

        fun verify(env: Environment, secret: String) {
            if (env.acceptsProfiles(Profiles.of("prod"))) {
                check(secret.length >= MIN_LENGTH) {
                    "BFF_SHARED_SECRET must have at least $MIN_LENGTH characters in prod (same value on Railway and Vercel). " +
                        "Without it every visitor shares one rate-limit bucket."
                }
            }
        }
    }
}
