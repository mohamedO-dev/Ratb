package com.sabbeh.data.asr.vosk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoskResultParserTest {
    @Test
    fun `partial text is extracted`() {
        assertEquals("السلام", VoskResultParser.partial("""{"partial" : "السلام"}"""))
    }

    @Test
    fun `final text and mean confidence are extracted`() {
        val result = VoskResultParser.final(
            """
            {"text":"بسم الله الرحمن الرحيم",
             "result":[
               {"conf":0.9,"word":"بسم"},
               {"conf":0.7,"word":"الله"},
               {"conf":0.5,"word":"الرحمن"}
             ]}
            """.trimIndent()
        )

        assertEquals("بسم الله الرحمن الرحيم", result?.text)
        assertEquals(0.7f, result?.confidence!!, 0.0001f)
    }

    @Test
    fun `final results without word confidence have no confidence`() {
        val result = VoskResultParser.final("""{"text":"سبحان الله"}""")

        assertEquals("سبحان الله", result?.text)
        assertNull(result?.confidence)
    }

    @Test
    fun `empty and malformed results are safe`() {
        assertEquals("", VoskResultParser.partial(""))
        assertEquals("", VoskResultParser.partial("not json"))
        assertNull(VoskResultParser.final("not json"))
        assertNull(VoskResultParser.final("{}"))
        assertNull(VoskResultParser.final("""{"text":"  "}"""))
    }

    @Test
    fun `confidence is clamped`() {
        val result = VoskResultParser.final(
            """{"text":"x","result":[{"conf":2.9},{"conf":-1.0}]}"""
        )

        assertEquals(0.95f, result?.confidence!!, 0.0001f)
    }
}
