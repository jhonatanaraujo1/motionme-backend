package com.motionme

import com.motionme.provider.ProviderRequest
import com.motionme.provider.ProviderStatus
import com.motionme.provider.VideoProvider
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.SimpleDriverDataSource
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.util.UUID

/** Provedor controlavel pelos testes (substitui o simulado). */
class FakeVideoProvider : VideoProvider {
    override val name = "fake"
    @Volatile var failSubmit = false
    /** Liga a "escolha de pessoa" (CHARACTER_REPLACE) neste provedor de teste. */
    @Volatile var personPick = false
    override val supportsPersonPick: Boolean get() = personPick
    /** Quantas pessoas o provedor de teste troca de uma vez (os testes baixam para 1 para provar o limite). */
    @Volatile var maxPeople = 4
    override val maxPersonReplacements: Int get() = maxPeople
    @Volatile var status: ProviderStatus = ProviderStatus.Processing
    /** Ultimo pedido recebido, para os testes verificarem o que seguiria para o provedor real. */
    @Volatile var lastRequest: ProviderRequest? = null

    override fun submit(request: ProviderRequest): String {
        lastRequest = request
        if (failSubmit) throw IllegalStateException("provider down")
        return "fake-" + request.jobId
    }

    override fun poll(providerJobId: String): ProviderStatus = status
}

/** Stripe controlavel pelos testes (o recuperador de pagamentos pergunta-lhe pelas sessoes). */
class FakeStripeSessions : com.motionme.service.StripeSessions {
    val sessions = java.util.concurrent.ConcurrentHashMap<String, com.motionme.service.StripeSessionInfo>()
    @Volatile var failingSessionIds: Set<String> = emptySet()

    override fun retrieve(sessionId: String): com.motionme.service.StripeSessionInfo? {
        if (sessionId in failingSessionIds) throw IllegalStateException("stripe down")
        return sessions[sessionId]
    }

    /** payment_intent -> valor do metadado `app` (ausente = sem marca). */
    val paymentIntentApps = java.util.concurrent.ConcurrentHashMap<String, String>()
    @Volatile var failingIntentLookup = false

    override fun paymentIntentApp(paymentIntentId: String): String? {
        if (failingIntentLookup) throw IllegalStateException("stripe down")
        return paymentIntentApps[paymentIntentId]
    }
}

@TestConfiguration
class FakeProviderConfig {
    @Bean
    @Primary
    fun fakeStripeSessions() = FakeStripeSessions()

    @Bean
    @Primary
    fun fakeVideoProvider() = FakeVideoProvider()

    @Bean
    @Primary
    fun capturingEmailSender() = CapturingEmailSender()

    @Bean
    @Primary
    fun inMemoryObjectStorage() = InMemoryObjectStorage()
}

@SpringBootTest
@ActiveProfiles("test")
@Import(FakeProviderConfig::class)
abstract class IntegrationTestBase {
    @Autowired protected lateinit var jdbc: JdbcClient
    @Autowired protected lateinit var mailbox: CapturingEmailSender

    @Autowired protected lateinit var baseLedger: com.motionme.service.LedgerService

    /** Pagamento legitimo ja confirmado (CREATED -> PAID), SEM creditar: o credito e o que cada teste exercita. */
    protected fun paidPayment(user: UUID, coins: Int = 100, cents: Int = 499): UUID {
        val id = UUID.randomUUID()
        val pkg = jdbc.sql("SELECT id FROM coin_packages WHERE code = 'STARTER'").query { rs, _ -> rs.getObject(1, UUID::class.java) }.single()
        jdbc.sql("INSERT INTO payments (id, user_id, package_id, coins, amount_cents, currency, withdrawal_waiver_at) VALUES (:id, :u, :p, :c, :a, 'eur', now())")
            .param("id", id).param("u", user).param("p", pkg).param("c", coins).param("a", cents).update()
        jdbc.sql("UPDATE payments SET status = 'PAID', paid_at = now() WHERE id = :id").param("id", id).update()
        return id
    }

    /** Da moedas a um utilizador pelo unico caminho legitimo: pagamento PAID + credito PURCHASE com a chave canonica. */
    protected fun fund(user: UUID, coins: Long): UUID {
        val pay = paidPayment(user, coins.toInt())
        baseLedger.credit(user, com.motionme.domain.LedgerKind.PURCHASE, coins, "purchase:$pay", "PAYMENT", pay.toString())
        return pay
    }

    protected fun newUser(): UUID {
        val id = UUID.randomUUID()
        jdbc.sql("INSERT INTO users (id, email, password_hash) VALUES (:id, :e, 'x')")
            .param("id", id).param("e", "$id@test.local").update()
        jdbc.sql("INSERT INTO wallets (user_id) VALUES (:id)").param("id", id).update()
        return id
    }

    companion object {
        // Container unico por JVM: reaproveitado por todas as classes de teste.
        // Cada contexto Spring dos testes abre o seu pool (20); com 5 ou mais contextos os 100 por defeito esgotavam-se.
        internal val postgres = PostgreSQLContainer("postgres:16-alpine")
            .apply { withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=300"); start() }
        const val RUNTIME_USER = "motionme_app"
        const val RUNTIME_PASSWORD = "test-only-runtime-pass-0123456789"

        /** Conexao como role DONA (migracao): usada so para provar o que o runtime NAO pode e a defesa em camadas. */
        val ownerJdbc: JdbcClient by lazy {
            JdbcClient.create(SimpleDriverDataSource(org.postgresql.Driver(), postgres.jdbcUrl, postgres.username, postgres.password))
        }

        @JvmStatic
        @DynamicPropertySource
        fun datasource(registry: DynamicPropertyRegistry) {
            // Flyway = role dona do schema (superuser do container); app = role de runtime de privilegio minimo.
            registry.add("spring.flyway.url", postgres::getJdbcUrl)
            registry.add("spring.flyway.user", postgres::getUsername)
            registry.add("spring.flyway.password", postgres::getPassword)
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username") { RUNTIME_USER }
            registry.add("spring.datasource.password") { RUNTIME_PASSWORD }
            registry.add("app.ops.alert-email") { "ops@test.local" }
            registry.add("app.preview.enabled") { "true" }
            // 100c com previas de 47c (custo real do swap, V25) = exatamente 2 previas por dia; a 3.a (141c) e recusada.
            registry.add("app.preview.daily-cap-cents") { "100" }
        }
    }
}
