package com.goodcontent.oc2rmachinecontrols.compat.adapters.kinetics

import com.simibubi.create.content.kinetics.speedController.SpeedControllerBlockEntity

class RotationSpeedControllerAdapter(
    private val blockEntity: SpeedControllerBlockEntity
) {
    private fun speedBehaviour() = blockEntity.requireLiveServer("speed controller").let {
        requireNotNull(blockEntity.targetSpeed) { "speed controller target speed behaviour is unavailable" }
    }

    fun getTargetSpeed(): Float = speedBehaviour().value.toFloat()

    fun setTargetSpeed(speed: Int) {
        speedBehaviour().setValue(speed)
    }
}
