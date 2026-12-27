package com.goodcontent.oc2rmachinecontrols.compat.adapters.kinetics

import com.goodcontent.oc2rmachinecontrols.compat.errors.CreatePeripheralException
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.entity.BlockEntity

/** Device callbacks can outlive a bus scan. Never act on a detached or replaced machine. */
internal fun BlockEntity.liveServer(): ServerLevel? {
    val server = level as? ServerLevel ?: return null
    return server.takeIf { !isRemoved && it.hasChunkAt(blockPos) && it.getBlockEntity(blockPos) === this }
}

internal fun BlockEntity.requireLiveServer(peripheral: String): ServerLevel = liveServer()
    ?: throw CreatePeripheralException("$peripheral is no longer present on the server")
