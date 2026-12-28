package com.goodcontent.oc2rmachinecontrols.compat.providers

import com.goodcontent.oc2rmachinecontrols.api.devices.BaseCreateDevice
import com.goodcontent.oc2rmachinecontrols.compat.adapters.kinetics.liveServer
import li.cil.oc2.api.bus.device.Device
import li.cil.oc2.api.bus.device.provider.BlockDeviceProvider
import li.cil.oc2.api.bus.device.provider.BlockDeviceQuery
import li.cil.oc2.api.util.Invalidatable
import net.minecraft.world.level.block.entity.BlockEntity

class CreateBlockEntityDeviceProvider<T : BlockEntity>(
    private val blockEntityClass: Class<T>,
    private val factory: (T) -> BaseCreateDevice<*>
) : BlockDeviceProvider {
    override fun getDevice(query: BlockDeviceQuery): Invalidatable<Device> {
        val level = query.getLevel()
        val pos = query.getQueryPosition()
        if (!level.hasChunkAt(pos)) return Invalidatable.empty()
        val blockEntity = level.getBlockEntity(pos) ?: return Invalidatable.empty()
        if (!blockEntityClass.isInstance(blockEntity) || blockEntity.liveServer() == null) return Invalidatable.empty()
        val lease = MachineDeviceLifetime.lease(blockEntity) ?: return Invalidatable.empty()
        return lease.acquire { factory(blockEntityClass.cast(blockEntity)).toObjectDevice() }
    }
}
