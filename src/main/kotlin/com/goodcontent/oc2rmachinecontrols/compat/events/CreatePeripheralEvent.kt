package com.goodcontent.oc2rmachinecontrols.compat.events

data class CreatePeripheralEvent(
    val name: String,
    val payload: Map<String, Any?> = emptyMap()
)
