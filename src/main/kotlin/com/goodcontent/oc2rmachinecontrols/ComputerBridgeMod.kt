package com.goodcontent.oc2rmachinecontrols

import com.goodcontent.oc2rmachinecontrols.compat.events.CreateEventBridge
import com.goodcontent.oc2rmachinecontrols.compat.providers.MachineDeviceLifetime
import com.goodcontent.oc2rmachinecontrols.integration.oc2r.Oc2rCreateProviders
import com.mojang.logging.LogUtils
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext
import org.slf4j.Logger

@Mod(ComputerBridgeMod.MOD_ID)
class ComputerBridgeMod {
    init {
        val modBus = FMLJavaModLoadingContext.get().modEventBus
        Oc2rCreateProviders.BLOCK_DEVICE_PROVIDERS.register(modBus)
        modBus.addListener(MachineDeviceLifetime::register)
        MinecraftForge.EVENT_BUS.addGenericListener(BlockEntity::class.java, MachineDeviceLifetime::attach)
        CreateEventBridge.initialize()
        LOGGER.info("Loaded {}", MOD_ID)
    }

    companion object {
        const val MOD_ID: String = "oc2r_machine_controls"
        val LOGGER: Logger = LogUtils.getLogger()
    }
}
