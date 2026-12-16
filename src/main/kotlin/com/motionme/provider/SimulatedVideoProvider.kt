package com.motionme.provider

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Somente dev/teste (VIDEO_PROVIDER=simulated). Nao gera video: conclui apos alguns segundos. */
@Component
@ConditionalOnProperty(prefix = "app", name = ["video-provider"], havingValue = "simulated")
class SimulatedVideoProvider : VideoProvider {
    override val name = "simulated"
    private val submitted = ConcurrentHashMap<String, Instant>()

    override fun submit(request: ProviderRequest): String {
        val id = "sim-" + UUID.randomUUID()
        submitted[id] = Instant.now()
        return id
    }

    override fun poll(providerJobId: String): ProviderStatus {
        val at = submitted[providerJobId] ?: return ProviderStatus.Failed("unknown simulated job")
        return if (Instant.now().isBefore(at.plusSeconds(3))) {
            ProviderStatus.Processing
        } else {
            ProviderStatus.Succeeded("https://example.invalid/simulated/$providerJobId.mp4")
        }
    }
}
