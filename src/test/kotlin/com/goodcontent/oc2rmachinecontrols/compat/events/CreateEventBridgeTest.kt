package com.goodcontent.oc2rmachinecontrols.compat.events

import kotlin.test.Test
import kotlin.test.assertEquals

class CreateEventBridgeTest {
    @Test fun `ticks subscribed valid sources`() {
        val registry = CreateEventRegistry()
        val source = FakeTrackedSource()
        registry.track(source)
        registry.tick()
        registry.tick()
        assertEquals(2, source.ticks)
    }

    @Test fun `prunes unsubscribed or invalid sources before ticking`() {
        val registry = CreateEventRegistry()
        val unsubscribed = FakeTrackedSource(subscribed = false)
        val invalid = FakeTrackedSource(valid = false)
        val active = FakeTrackedSource()
        registry.track(unsubscribed)
        registry.track(invalid)
        registry.track(active)
        registry.tick()
        unsubscribed.subscribed = true
        invalid.valid = true
        registry.tick()
        assertEquals(0, unsubscribed.ticks)
        assertEquals(0, invalid.ticks)
        assertEquals(2, active.ticks)
    }

    @Test fun `reentrant untracking cannot remove an equal independent source or interrupt its tick`() {
        val registry = CreateEventRegistry()
        val first = FakeTrackedSource()
        val second = FakeTrackedSource()
        val later = FakeTrackedSource()
        first.onTick = {
            registry.untrack(first)
            registry.track(later)
        }
        registry.track(first)
        registry.track(second)
        registry.tick()
        assertEquals(1, first.ticks)
        assertEquals(1, second.ticks)
        assertEquals(0, later.ticks)
        registry.tick()
        assertEquals(1, first.ticks)
        assertEquals(2, second.ticks)
        assertEquals(1, later.ticks)
    }

    private class FakeTrackedSource(
        var subscribed: Boolean = true,
        var valid: Boolean = true
    ) : TrackedCreateEventSource {
        var ticks = 0
        var onTick: () -> Unit = {}

        override fun hasSubscribers(): Boolean = subscribed
        override fun isValidSource(): Boolean = valid
        override fun bridgeTick() {
            ticks += 1
            onTick()
        }
        override fun equals(other: Any?) = other is FakeTrackedSource
        override fun hashCode() = 1
    }
}
