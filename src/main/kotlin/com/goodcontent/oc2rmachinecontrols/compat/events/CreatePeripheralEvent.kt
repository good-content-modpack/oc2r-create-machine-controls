package com.goodcontent.oc2rmachinecontrols.compat.events

data class CreatePeripheralEvent(
    val name: String,
    val payload: Map<String, Any?> = emptyMap()
) {
    init { require(!payload.containsKey(NAME_KEY)) { "Reserved payload key: $NAME_KEY" } }

    internal companion object { const val NAME_KEY = "event" }
}
