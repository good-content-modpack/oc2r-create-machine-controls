package com.goodcontent.oc2rmachinecontrols.gametest

import com.goodcontent.oc2rmachinecontrols.ComputerBridgeMod
import com.goodcontent.oc2rmachinecontrols.compat.errors.CreatePeripheralException
import com.goodcontent.oc2rmachinecontrols.compat.events.CreateEventRegistry
import com.goodcontent.oc2rmachinecontrols.compat.events.TrackedCreateEventSource
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraftforge.gametest.GameTestHolder

@GameTestHolder(ComputerBridgeMod.MOD_ID)
object ComputerBridgeGameTests {
    @JvmStatic
    @GameTest(template = "blank")
    fun eventBridgePrunesInvalidSources(helper: GameTestHelper) {
        val registry = CreateEventRegistry()
        val invalid = GameTestTrackedSource(valid = false)
        val active = GameTestTrackedSource()

        registry.track(invalid)
        registry.track(active)
        registry.tick()
        invalid.valid = true
        registry.tick()

        helper.assertTrue(invalid.ticks == 0, "Expected invalid source to stay pruned after becoming valid")
        helper.assertTrue(active.ticks == 2, "Expected valid subscribed source to tick twice")
        helper.succeed()
    }

    @JvmStatic
    @GameTest(template = "blank")
    fun scriptingReportsOnlyCommittedStickerChanges(helper: GameTestHelper) {
        val pos = net.minecraft.core.BlockPos(1, 1, 1)
        helper.setBlock(pos, com.simibubi.create.AllBlocks.STICKER.get())
        val block = helper.getBlockEntity(pos) as com.simibubi.create.content.contraptions.chassis.StickerBlockEntity
        val device = com.goodcontent.oc2rmachinecontrols.api.devices.StickerDevice(block,
            com.goodcontent.oc2rmachinecontrols.compat.adapters.kinetics.StickerAdapter(block))
        val collector = OperationCollector(block)
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(collector)
        try {
            device.isExtended()
            helper.assertTrue(collector.changes == 0, "Reading state cannot report an operation")
            helper.assertTrue(device.extend(), "Successful extension must report success")
            helper.assertTrue(collector.changes == 1, "The committed extension must report once")
            helper.assertTrue(!device.extend(), "An already extended sticker must report a no-op")
            helper.assertTrue(collector.changes == 1, "An already extended sticker is a no-op")
            helper.assertTrue(device.retract(), "Successful retraction must report success")
            helper.assertTrue(collector.changes == 2, "A distinct retraction must report its change")
            helper.assertTrue(collector.observations == listOf("extend:false:true:true", "retract:true:false:false"),
                "Expected ordered committed sticker state at event dispatch: ${collector.observations}")

            helper.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR)
            helper.setBlock(pos, com.simibubi.create.AllBlocks.STICKER.get())
            val replacement = helper.getBlockEntity(pos) as com.simibubi.create.content.contraptions.chassis.StickerBlockEntity
            helper.assertTrue(replacement !== block, "Expected a fresh block entity at the same location")
            val staleRead = runCatching { device.isExtended() }.exceptionOrNull()
            val staleWrite = runCatching { device.toggle() }.exceptionOrNull()
            helper.assertTrue(staleRead is CreatePeripheralException && staleWrite is CreatePeripheralException,
                "Old RPC device must reject both reads and writes")
            helper.assertTrue(!replacement.isBlockStateExtended && collector.changes == 2,
                "Stale RPC changed the replacement or reported a successful operation")
            helper.succeed()
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(collector)
        }
    }

    class OperationCollector(private val machine: com.simibubi.create.content.contraptions.chassis.StickerBlockEntity) {
        val observations = mutableListOf<String>()
        val changes get() = observations.size
        @net.minecraftforge.eventbus.api.SubscribeEvent
        fun changed(event: com.goodcontent.oc2rmachinecontrols.api.events.MachineOperationEvent) {
            if (event.machine === machine) observations += "${event.operation}:${event.before}:${event.after}:${machine.isBlockStateExtended}"
        }
    }

    private class GameTestTrackedSource(
        private val subscribed: Boolean = true,
        var valid: Boolean = true
    ) : TrackedCreateEventSource {
        var ticks = 0

        override fun hasSubscribers(): Boolean = subscribed

        override fun isValidSource(): Boolean = valid

        override fun bridgeTick() {
            ticks += 1
        }
    }
}
