package com.motionme.email

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ResendEmailSenderTest {
    @Test
    fun `quotes and spaces around the whole sender value are removed`() {
        assertEquals("MotionMe <no-reply@motionme.pt>", ResendEmailSender.normalizeFrom("  \"MotionMe <no-reply@motionme.pt>\" "))
        assertEquals("no-reply@motionme.pt", ResendEmailSender.normalizeFrom("'no-reply@motionme.pt'"))
    }

    @Test
    fun `a quoted display name is kept as it is`() {
        val v = "\"MotionMe\" <no-reply@motionme.pt>"
        assertEquals(v, ResendEmailSender.normalizeFrom(v))
        assertTrue(ResendEmailSender.isValidFrom(v))
    }

    @Test
    fun `only an address or a name with an address between angle brackets is a valid sender`() {
        assertTrue(ResendEmailSender.isValidFrom("MotionMe <no-reply@mail.motionme.pt>"))
        assertTrue(ResendEmailSender.isValidFrom("no-reply@motionme.pt"))
        listOf("", "MotionMe", "MotionMe no-reply@motionme.pt", "no-reply@motionme", "MotionMe <no-reply@motionme.pt", "<>")
            .forEach { assertFalse(ResendEmailSender.isValidFrom(it), "devia ser invalido: '$it'") }
    }

    @Test
    fun `the reason from resend is reported without any e-mail address`() {
        val msg = ResendEmailSender.describeError(422, """{"statusCode":422,"name":"invalid_from_address","message":"Invalid from field pessoa@exemplo.pt"}""")
        assertEquals("Resend responded HTTP 422 (invalid_from_address: Invalid from field ***@***)", msg)
    }

    @Test
    fun `html and reply-to are only sent when they exist`() {
        val so = ResendEmailSender.payload("B <no-reply@b.pt>", null, "a@x.pt", "Assunto", "texto", null)
        assertEquals(setOf("from", "to", "subject", "text"), so.keys)
        val completo = ResendEmailSender.payload("B <no-reply@b.pt>", "ola@b.pt", "a@x.pt", "Assunto", "texto", "<p>x</p>")
        assertEquals("<p>x</p>", completo["html"])
        assertEquals("ola@b.pt", completo["reply_to"])
        assertEquals("texto", completo["text"])
    }

    @Test
    fun `an unreadable error body still reports the status`() {
        assertEquals("Resend responded HTTP 500", ResendEmailSender.describeError(500, "<html>boom</html>"))
        assertEquals("Resend responded HTTP 401", ResendEmailSender.describeError(401, null))
    }
}
