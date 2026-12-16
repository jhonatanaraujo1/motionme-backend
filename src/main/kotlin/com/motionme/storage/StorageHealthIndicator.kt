package com.motionme.storage

import org.springframework.boot.health.contributor.Health
import org.springframework.boot.health.contributor.HealthIndicator
import org.springframework.stereotype.Component

/**
 * /actuator/health e publico (probe do Railway): o resultado e guardado 10 s para que pedidos anonimos
 * repetidos nao se traduzam em chamadas ao storage (SEC-15).
 */
@Component("storage")
class StorageHealthIndicator(private val storage: ObjectStorage) : HealthIndicator {
    @Volatile private var cachedAt = 0L
    @Volatile private var cachedUp = false

    override fun health(): Health {
        val now = System.nanoTime()
        if (cachedAt != 0L && now - cachedAt < TTL_NANOS) return if (cachedUp) Health.up().build() else Health.down().build()
        val up = try {
            storage.ping()
            true
        } catch (e: Exception) {
            false
        }
        cachedUp = up
        cachedAt = now
        return if (up) Health.up().build() else Health.down().build()
    }

    private companion object {
        const val TTL_NANOS = 10_000_000_000L
    }
}
