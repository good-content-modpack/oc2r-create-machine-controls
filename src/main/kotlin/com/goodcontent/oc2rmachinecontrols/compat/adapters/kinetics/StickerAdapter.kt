package com.goodcontent.oc2rmachinecontrols.compat.adapters.kinetics

import com.simibubi.create.AllBlocks
import com.simibubi.create.content.contraptions.chassis.StickerBlock
import com.simibubi.create.content.contraptions.chassis.StickerBlockEntity
import net.minecraft.world.level.block.Block

class StickerAdapter(
    private val blockEntity: StickerBlockEntity
) {
    fun isExtended(): Boolean {
        blockEntity.requireLiveServer("sticker")
        return blockEntity.isBlockStateExtended
    }

    fun isAttachedToBlock(): Boolean = isExtended() && blockEntity.isAttachedToBlock

    fun extend(): Boolean = updateExtendedState { true }
    fun retract(): Boolean = updateExtendedState { false }
    fun toggle(): Boolean = updateExtendedState { !it }

    private fun updateExtendedState(target: (Boolean) -> Boolean): Boolean {
        val level = blockEntity.requireLiveServer("sticker")
        val pos = blockEntity.blockPos
        val state = level.getBlockState(pos)
        if (!AllBlocks.STICKER.has(state)) return false
        val current = state.getValue(StickerBlock.EXTENDED)
        val next = target(current)
        if (current == next || !level.setBlock(pos, state.setValue(StickerBlock.EXTENDED, next), Block.UPDATE_CLIENTS)) return false
        return blockEntity.liveServer() === level && blockEntity.isBlockStateExtended == next
    }
}
