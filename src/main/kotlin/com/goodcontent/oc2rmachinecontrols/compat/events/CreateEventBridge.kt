package com.goodcontent.oc2rmachinecontrols.compat.events

import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.TickEvent
import net.minecraftforge.event.server.ServerStoppedEvent
import net.minecraftforge.eventbus.api.SubscribeEvent

object CreateEventBridge {
    private val registry = CreateEventRegistry()
    private var initialized = false

    fun initialize() {
        if (initialized) {
            return
        }
        initialized = true
        MinecraftForge.EVENT_BUS.register(this)
    }

    fun track(source: TrackedCreateEventSource) {
        registry.track(source)
    }

    fun untrack(source: TrackedCreateEventSource) {
        registry.untrack(source)
    }

    @SubscribeEvent
    fun handleServerTick(event: TickEvent.ServerTickEvent) {
        if (event.phase != TickEvent.Phase.END) {
            return
        }

        registry.tick()
    }

    @SubscribeEvent
    fun handleServerStopped(@Suppress("UNUSED_PARAMETER") event: ServerStoppedEvent) {
        registry.clear()
    }
}

/** Address equality is useful for the bus, but a replacement device is a different event source. */
internal class CreateEventRegistry {
    private class SourceKey(val source: TrackedCreateEventSource) {
        override fun equals(other: Any?) = other is SourceKey && source === other.source
        override fun hashCode() = System.identityHashCode(source)
    }
    private val trackedSources = linkedSetOf<SourceKey>()

    fun track(source: TrackedCreateEventSource) { trackedSources += SourceKey(source) }
    fun untrack(source: TrackedCreateEventSource) { trackedSources -= SourceKey(source) }
    fun clear() = trackedSources.clear()

    fun tick() {
        for (key in trackedSources.toList()) {
            if (key !in trackedSources) continue
            val source = key.source
            if (!source.hasSubscribers() || !source.isValidSource()) {
                trackedSources.remove(key)
                continue
            }
            source.bridgeTick()
        }
    }
}
