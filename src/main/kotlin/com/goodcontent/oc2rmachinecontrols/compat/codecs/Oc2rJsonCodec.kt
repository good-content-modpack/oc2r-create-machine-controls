package com.goodcontent.oc2rmachinecontrols.compat.codecs

import com.goodcontent.oc2rmachinecontrols.compat.events.CreatePeripheralEvent
import com.google.gson.JsonNull
import com.google.gson.JsonObject

object Oc2rJsonCodec {
    fun toJson(event: CreatePeripheralEvent): JsonObject {
        val json = JsonObject()
        json.addProperty(CreatePeripheralEvent.NAME_KEY, event.name)
        event.payload.forEach { (key, value) ->
            // A caller may retain a mutable backing map and add a reserved key later.
            if (key == CreatePeripheralEvent.NAME_KEY) return@forEach
            when (value) {
                null -> json.add(key, JsonNull.INSTANCE)
                is Boolean -> json.addProperty(key, value)
                is Number -> json.addProperty(key, value)
                is String -> json.addProperty(key, value)
                else -> json.addProperty(key, value.toString())
            }
        }
        return json
    }
}
