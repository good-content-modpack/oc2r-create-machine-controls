package com.goodcontent.oc2rmachinecontrols.compat.providers

import com.goodcontent.oc2rmachinecontrols.ComputerBridgeMod
import com.goodcontent.oc2rmachinecontrols.integration.oc2r.Oc2rCreateProviders
import li.cil.oc2.api.bus.device.Device
import net.minecraft.core.Direction
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraftforge.common.capabilities.Capability
import net.minecraftforge.common.capabilities.CapabilityManager
import net.minecraftforge.common.capabilities.CapabilityToken
import net.minecraftforge.common.capabilities.ICapabilityProvider
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent
import net.minecraftforge.common.util.LazyOptional
import net.minecraftforge.event.AttachCapabilitiesEvent

internal object MachineDeviceLifetime {
    private val id = ResourceLocation.fromNamespaceAndPath(ComputerBridgeMod.MOD_ID, "machine_device_lifetime")
    private val capability = CapabilityManager.get(object : CapabilityToken<MachineLease>() {})
    private class MachineLease(val lease: DeviceLease<Device> = DeviceLease())

    fun register(event: RegisterCapabilitiesEvent) = event.register(MachineLease::class.java)

    fun attach(event: AttachCapabilitiesEvent<BlockEntity>) {
        if (!Oc2rCreateProviders.supports(event.`object`)) return
        val provider = Provider()
        event.addCapability(id, provider)
        event.addListener(provider::invalidate)
    }

    fun lease(owner: BlockEntity): DeviceLease<Device>? = owner.getCapability(capability).resolve().orElse(null)?.lease

    private class Provider : ICapabilityProvider {
        private var current: LazyOptional<MachineLease>? = null

        override fun <T : Any> getCapability(cap: Capability<T>, side: Direction?): LazyOptional<T> {
            if (cap !== capability) return LazyOptional.empty()
            return (current ?: LazyOptional.of { MachineLease() }.also { current = it }).cast()
        }

        fun invalidate() {
            val previous = current ?: return
            current = null
            try { previous.ifPresent { it.lease.revoke() } }
            finally { previous.invalidate() }
        }
    }
}
