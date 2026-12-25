package com.motionme.config

import com.motionme.email.ResendEmailSender
import org.junit.jupiter.api.Test
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SiteAddressTest {
    @Test
    fun `only a real public address counts as the site`() {
        assertEquals("https://baila.pt", SiteAddress.base(" https://Baila.pt/ "))
        assertEquals("https://www.baila.pt", SiteAddress.base("https://www.baila.pt"))
        assertEquals("http://localhost:3000", SiteAddress.base("http://localhost:3000"))
        listOf("", "baila.pt", "http://baila.pt", "https://SEU-DOMINIO-VERCEL", "https://baila.pt/loja", "https://a@baila.pt", "https://baila.pt?x=1", "ftp://baila.pt")
            .forEach { assertNull(SiteAddress.base(it), "devia ser recusado: '$it'") }
    }

    @Test
    fun `the sender follows the domain, and there is none on a borrowed address`() {
        assertEquals("Baila Já <no-reply@baila.pt>", SiteAddress.sender("https://www.baila.pt", "Baila Já"))
        assertEquals("Baila <no-reply@baila.pt>", SiteAddress.sender("https://baila.pt", "\"Baila\" <>"))
        assertTrue(ResendEmailSender.isValidFrom(SiteAddress.sender("https://baila.pt", "Baila")!!))
        listOf("https://motionme-ai.vercel.app", "http://localhost:3000", "https://SEU-DOMINIO", "").forEach { assertNull(SiteAddress.sender(it, "Baila"), it) }
    }
}

/** O dia da troca, com o application.yml verdadeiro: so APP_PUBLIC_URL e APP_BRAND_NAME mudam; as outras ficam velhas ou vazias. */
class RenameDayTest {
    @EnableConfigurationProperties(AppProperties::class)
    class Cfg

    private fun runner(vararg vars: String) = ApplicationContextRunner()
        .withInitializer(ConfigDataApplicationContextInitializer())
        .withUserConfiguration(Cfg::class.java, SiteAddressCheck::class.java)
        .withSystemProperties("spring.profiles.active=prod")
        .withPropertyValues(
            "VIDEO_PROVIDER=simulated", "EMAIL_PROVIDER=resend", "RESEND_API_KEY=re_test", "JWT_SECRET=x", "STRIPE_SECRET_KEY=x", "STRIPE_WEBHOOK_SECRET=x",
            "STORAGE_REGION=x", "STORAGE_BUCKET=x", "STORAGE_ACCESS_KEY=x", "STORAGE_SECRET_KEY=x", *vars,
        )

    @Test
    fun `changing the domain and the name is enough, even with the old addresses still there`() {
        runner(
            "APP_PUBLIC_URL=https://baila.pt", "APP_BRAND_NAME=Baila",
            "STRIPE_SUCCESS_URL=https://motionme-ai.vercel.app/?checkout=success", "STRIPE_CANCEL_URL=https://motionme-ai.vercel.app/?checkout=cancel",
            "CORS_ALLOWED_ORIGINS=https://motionme-ai.vercel.app", "EMAIL_FROM=MotionMe <no-reply@SEU-DOMINIO-VERIFICADO>",
        ).run { ctx ->
            assertNull(ctx.startupFailure)
            val p = ctx.getBean(AppProperties::class.java)
            assertEquals("https://baila.pt/?checkout=success", p.checkoutSuccessUrl)
            assertEquals("https://baila.pt/?checkout=cancel", p.checkoutCancelUrl)
            assertEquals(listOf("https://baila.pt", "https://motionme-ai.vercel.app"), p.corsOrigins)
            assertEquals("Baila", p.brandName)
            assertEquals("Baila <no-reply@baila.pt>", ResendEmailSender(p).sender)
        }
    }

    @Test
    fun `the other variables can be deleted`() {
        runner("APP_PUBLIC_URL=https://baila.pt").run { ctx ->
            assertNull(ctx.startupFailure)
            assertEquals(listOf("https://baila.pt"), ctx.getBean(AppProperties::class.java).corsOrigins)
        }
    }

    @Test
    fun `today, without a domain, nothing changes - payments return to the same place and no e-mail is attempted from vercel`() {
        runner(
            "APP_PUBLIC_URL=https://motionme-ai.vercel.app", "CORS_ALLOWED_ORIGINS=https://motionme-ai.vercel.app",
            "EMAIL_FROM=MotionMe <no-reply@SEU-DOMINIO-VERIFICADO>",
        ).run { ctx ->
            val p = ctx.getBean(AppProperties::class.java)
            assertEquals("https://motionme-ai.vercel.app/?checkout=success", p.checkoutSuccessUrl)
            assertEquals(listOf("https://motionme-ai.vercel.app"), p.corsOrigins)
            assertEquals("MotionMe <no-reply@SEU-DOMINIO-VERIFICADO>", ResendEmailSender(p).sender)
        }
    }

    @Test
    fun `an unusable address falls back to the explicit payment addresses, or refuses to start`() {
        runner("APP_PUBLIC_URL=https://SEU-DOMINIO", "STRIPE_SUCCESS_URL=https://loja.pt/ok", "STRIPE_CANCEL_URL=https://loja.pt/nao").run { ctx ->
            assertNull(ctx.startupFailure)
            assertEquals("https://loja.pt/ok", ctx.getBean(AppProperties::class.java).checkoutSuccessUrl)
        }
        runner("APP_PUBLIC_URL=https://SEU-DOMINIO").run { ctx -> assertNotNull(ctx.startupFailure) }
    }
}
