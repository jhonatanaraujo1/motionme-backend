package com.motionme.provider

import com.motionme.domain.JobType
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Corpos enviados ao fal, verificados SEM rede, sem chave e sem gastar: o som e desligado por defeito (seguro) e so um
 * pedido que o ligue explicitamente (template aprovado) o mantem. O resto do corpo nao pode mudar por causa do som.
 */
class FalRequestBodiesTest {
    private fun req(type: JobType = JobType.MOTION_TRANSFER, scenery: String? = null, sound: Boolean? = null) =
        if (sound == null) ProviderRequest(UUID.randomUUID(), type, "https://p.test/photo", "https://v.test/ref", scenery, null)
        else ProviderRequest(UUID.randomUUID(), type, "https://p.test/photo", "https://v.test/ref", scenery, null, sound)

    @Test
    fun `sound is off by default in both modes`() {
        assertEquals(false, FalRequestBodies.motionTransfer(req())["keep_original_sound"])
        assertEquals(false, FalRequestBodies.swap(req(JobType.PERSON_SWAP))["original_sound_switch"])
    }

    @Test
    fun `an approved template keeps the original sound in both modes`() {
        assertEquals(true, FalRequestBodies.motionTransfer(req(sound = true))["keep_original_sound"])
        assertEquals(true, FalRequestBodies.swap(req(JobType.PERSON_SWAP, sound = true))["original_sound_switch"])
    }

    @Test
    fun `an explicit off stays off`() {
        assertEquals(false, FalRequestBodies.motionTransfer(req(sound = false))["keep_original_sound"])
        assertEquals(false, FalRequestBodies.swap(req(JobType.PERSON_SWAP, sound = false))["original_sound_switch"])
    }

    @Test
    fun `the sound flag changes nothing else in the motion transfer body`() {
        val off = FalRequestBodies.motionTransfer(req(scenery = "praia", sound = false))
        val on = FalRequestBodies.motionTransfer(req(scenery = "praia", sound = true))
        assertEquals(off.keys, on.keys)
        for (k in off.keys - "keep_original_sound") assertEquals(off[k], on[k], "campo $k mudou com o som")
        assertEquals("https://p.test/photo", on["image_url"])
        assertEquals("https://v.test/ref", on["video_url"])
        assertEquals("video", on["character_orientation"])
        assertEquals(true, on["enable_safety_checker"])
        assertEquals("praia", on["prompt"])
    }

    @Test
    fun `a blank scenery sends no prompt`() {
        assertFalse(FalRequestBodies.motionTransfer(req(scenery = "   ")).containsKey("prompt"))
        assertFalse(FalRequestBodies.motionTransfer(req(scenery = null)).containsKey("prompt"))
    }

    @Test
    fun `the sound flag changes nothing else in the swap body`() {
        val off = FalRequestBodies.swap(req(JobType.PERSON_SWAP, sound = false))
        val on = FalRequestBodies.swap(req(JobType.PERSON_SWAP, sound = true))
        assertEquals(off.keys, on.keys)
        for (k in off.keys - "original_sound_switch") assertEquals(off[k], on[k], "campo $k mudou com o som")
        assertEquals("person", on["mode"])
        assertEquals("720p", on["resolution"])
        assertEquals(true, on["enable_safety_checker"])
        assertTrue(on.containsKey("image_url") && on.containsKey("video_url"))
    }

    @Test
    fun `recast sends one reference photo, the chosen resolution and the safety checker`() {
        val body = FalRequestBodies.recast(req(JobType.CHARACTER_REPLACE), "768P")
        assertEquals("https://v.test/ref", body["video_url"])
        assertEquals(listOf("https://p.test/photo"), body["reference_image_urls"])
        assertEquals("768P", body["resolution"])
        assertEquals(true, body["enable_safety_checker"])
        assertFalse(body.containsKey("prompt"), "sem descricao o modelo troca a pessoa principal (verificado no teste real)")
        assertFalse(body.containsKey("image_url"))
    }

    @Test
    fun `recast with a description only replaces that person and keeps the others`() {
        val request = req(JobType.CHARACTER_REPLACE).copy(target = PersonTarget(1, 2, 0.5, "the man in the t-shirt on the right"))
        val prompt = FalRequestBodies.recast(request, "1080P")["prompt"] as String
        assertTrue("the man in the t-shirt on the right" in prompt)
        assertTrue("only" in prompt && "every other person exactly as in the original" in prompt)
        assertEquals("1080P", FalRequestBodies.recast(request, "1080P")["resolution"])
    }

    @Test
    fun `a blank description is ignored`() {
        val request = req(JobType.CHARACTER_REPLACE).copy(target = PersonTarget(1, 2, 0.5, "  "))
        assertFalse(FalRequestBodies.recast(request, "768P").containsKey("prompt"))
    }
}
