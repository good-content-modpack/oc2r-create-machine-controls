package com.goodcontent.oc2rmachinecontrols.compat.codecs

import com.goodcontent.oc2rmachinecontrols.compat.events.CreatePeripheralEvent
import com.google.gson.JsonNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class Oc2rJsonCodecTest {
    @Test
    fun `serializes supported payload types without losing event name`() {
        val json = Oc2rJsonCodec.toJson(
            CreatePeripheralEvent(
                "stress_change",
                mapOf(
                    "stress" to 12.5f,
                    "capacity" to 64,
                    "overstressed" to false,
                    "source" to "stressometer",
                    "missing" to null
                )
            )
        )

        assertEquals("stress_change", json["event"].asString)
        assertEquals(12.5f, json["stress"].asFloat)
        assertEquals(64, json["capacity"].asInt)
        assertEquals(false, json["overstressed"].asBoolean)
        assertEquals("stressometer", json["source"].asString)
        assertSame(JsonNull.INSTANCE, json["missing"])
    }

    @Test
    fun `event name is reserved even when payload supplies null or is mutated later`() {
        for (value in listOf("other", null)) {
            assertFailsWith<IllegalArgumentException> { CreatePeripheralEvent("original", mapOf("event" to value)) }
            val payload = mutableMapOf<String, Any?>("value" to 1)
            val event = CreatePeripheralEvent("original", payload)
            payload["event"] = value
            assertEquals("original", Oc2rJsonCodec.toJson(event)["event"].asString)
        }
    }

    @Test
    fun `serializes unknown payload values as strings`() {
        val json = Oc2rJsonCodec.toJson(
            CreatePeripheralEvent("custom", mapOf("value" to listOf("a", "b")))
        )

        assertEquals("[a, b]", json["value"].asString)
    }
}
