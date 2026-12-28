package com.goodcontent.oc2rmachinecontrols.compat.providers

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.test.fail

class DeviceLeaseTest {
    @Test
    fun `revoke notifies the real OC2R handle once and old lease cannot be reacquired`() {
        val lease = DeviceLease<Any>()
        val first = lease.acquire(::Any)
        assertSame(first, lease.acquire { fail("duplicate scan creates another device") })
        var invalidations = 0
        first.addListener { invalidations++ }
        lease.revoke()
        lease.revoke()
        assertFalse(first.isPresent)
        assertFalse(lease.acquire { fail("removed owner was revived by an old provider") }.isPresent)
        assertEquals(1, invalidations)
    }

    @Test
    fun `replacement has a fresh handle even if it reuses the old address`() {
        val address = "test:dimension/1,2,3"
        val previous = DeviceLease<String>()
        val old = previous.acquire { address }
        previous.revoke()
        val next = DeviceLease<String>().acquire { address }
        assertNotSame(old, next)
        assertEquals(address, next.get())
        assertTrue(next.isPresent)
        assertFalse(old.isPresent)
    }
}
