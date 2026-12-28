package com.goodcontent.oc2rmachinecontrols.compat.providers

import li.cil.oc2.api.util.Invalidatable
import java.lang.ref.WeakReference

/** One handle per live owner. A scan discarded by the bus is not retained by the owner. */
internal class DeviceLease<T : Any> {
    private var active: WeakReference<Invalidatable<T>>? = null
    private var revoked = false

    fun acquire(make: () -> T): Invalidatable<T> {
        if (revoked) return Invalidatable.empty()
        return active?.get()?.takeIf { it.isPresent } ?: Invalidatable.of(make()).also { active = WeakReference(it) }
    }

    fun revoke() {
        revoked = true
        val expired = active?.get()
        active = null
        expired?.invalidate()
    }
}
