package com.motionme

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler
import kotlin.test.assertTrue

/** Capacidade: as tarefas agendadas nao podem partilhar um unico fio (um export lento travaria polling e estornos). */
class WorkerSchedulingTest : IntegrationTestBase() {
    @Autowired lateinit var scheduler: ThreadPoolTaskScheduler

    @Test
    fun `scheduled tasks run on a pool, not on a single thread`() {
        assertTrue(scheduler.poolSize >= 4, "scheduler pool size is ${scheduler.poolSize}")
    }

    @Test
    fun `a slow cycle does not block another one`() {
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val ran = java.util.concurrent.atomic.AtomicBoolean(false)
        scheduler.execute { started.countDown(); release.await(20, java.util.concurrent.TimeUnit.SECONDS) } // ciclo lento
        assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS))
        val other = java.util.concurrent.CountDownLatch(1)
        scheduler.execute { ran.set(true); other.countDown() }
        assertTrue(other.await(5, java.util.concurrent.TimeUnit.SECONDS), "second task starved behind the slow one")
        release.countDown()
        assertTrue(ran.get())
    }
}
