package com.goodcontent.oc2rmachinecontrols.compat.adapters.kinetics

import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity

class CreativeMotorAdapter(
    private val blockEntity: CreativeMotorBlockEntity
) {
    private fun speedBehaviour() = blockEntity.requireLiveServer("creative motor").let {
        requireNotNull(blockEntity.generatedSpeed) { "creative motor speed behaviour is unavailable" }
    }

    fun getGeneratedSpeed(): Float = speedBehaviour().value.toFloat()

    fun setGeneratedSpeed(speed: Int) {
        speedBehaviour().setValue(speed)
    }
}
