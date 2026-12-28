package com.goodcontent.oc2rmachinecontrols.api.devices

import li.cil.oc2.api.bus.device.`object`.ObjectDevice
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.entity.BlockEntity

abstract class BaseCreateDevice<T : BlockEntity>(
    protected val blockEntity: T,
    vararg val typeNames: String
) {
    fun toObjectDevice(): ObjectDevice = ObjectDevice(this, *typeNames)

    protected fun requireLevel(): Level =
        requireNotNull(blockEntity.level) { "block entity is not attached to a level" }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || other.javaClass != javaClass) return false
        other as BaseCreateDevice<*>
        // Equality determines whether the native bus must replace the attached device object;
        // the bus still owns the stable identifier assigned to its position/side group.
        return blockEntity === other.blockEntity
    }

    override fun hashCode(): Int = System.identityHashCode(blockEntity)
}
