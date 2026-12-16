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
    @Volatile var status: ProviderStatus = ProviderStatus.Processing

    override fun submit(request: ProviderRequest): String {
        if (failSubmit) throw IllegalStateException("provider down")
        return "fake-" + request.jobId
    }

    override fun poll(providerJobId: String): ProviderStatus = status
}

@TestConfiguration
class FakeProviderConfig {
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

    protected fun newUser(): UUID {
        val id = UUID.randomUUID()
        jdbc.sql("INSERT INTO users (id, email, password_hash) VALUES (:id, :e, 'x')")
            .param("id", id).param("e", "$id@test.local").update()
        jdbc.sql("INSERT INTO wallets (user_id) VALUES (:id)").param("id", id).update()
        return id
    }

    companion object {
        // Container unico por JVM: reaproveitado por todas as classes de teste.
        private val postgres = PostgreSQLContainer("postgres:16-alpine").apply { start() }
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
        }
    }
}
