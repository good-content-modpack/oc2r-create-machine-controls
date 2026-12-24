package com.goodcontent.oc2rmachinecontrols.compat.events

interface TrackedCreateEventSource {
    fun hasSubscribers(): Boolean

    fun isValidSource(): Boolean

    fun bridgeTick()
}
