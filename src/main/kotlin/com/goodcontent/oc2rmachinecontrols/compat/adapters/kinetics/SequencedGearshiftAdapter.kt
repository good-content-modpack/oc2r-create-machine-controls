package com.goodcontent.oc2rmachinecontrols.compat.adapters.kinetics

import com.goodcontent.oc2rmachinecontrols.compat.errors.CreatePeripheralException
import com.simibubi.create.content.kinetics.transmission.sequencer.Instruction
import com.simibubi.create.content.kinetics.transmission.sequencer.InstructionSpeedModifiers
import com.simibubi.create.content.kinetics.transmission.sequencer.SequencedGearshiftBlockEntity
import com.simibubi.create.content.kinetics.transmission.sequencer.SequencerInstructions
import java.util.Vector
import kotlin.math.abs

class SequencedGearshiftAdapter(
    private val blockEntity: SequencedGearshiftBlockEntity
) {
    fun rotate(angle: Int, modifier: Int) {
        runInstruction(SequencerInstructions.TURN_ANGLE, angle, modifier)
    }

    fun move(distance: Int, modifier: Int) {
        runInstruction(SequencerInstructions.TURN_DISTANCE, distance, modifier)
    }

    private val program = GearshiftProgram()

    fun isRunning(): Boolean {
        blockEntity.requireLiveServer("sequenced gearshift")
        return !blockEntity.isIdle
    }

    private fun runInstruction(type: SequencerInstructions, value: Int, modifier: Int) {
        blockEntity.requireLiveServer("sequenced gearshift")
        program.start(blockEntity.instructions, { blockEntity.isIdle }, blockEntity::run, type, value, modifier)
    }
}

/** Create 6.0.8 has no separate transient sequence slot. Protect native programs before touching its vector. */
internal class GearshiftProgram {
    private var lastIssued: List<Instruction> = emptyList()
    private var lastSnapshot: net.minecraft.nbt.ListTag? = null

    fun start(instructions: Vector<Instruction>, isIdle: () -> Boolean, run: (Int) -> Unit,
              type: SequencerInstructions, value: Int, modifier: Int) {
        // Match Create 6.0.8's instruction editor bounds; abs(Int.MIN_VALUE) must not wrap.
        val max = when (type) {
            SequencerInstructions.TURN_ANGLE -> 360
            SequencerInstructions.TURN_DISTANCE -> 128
            else -> throw CreatePeripheralException("unsupported gearshift instruction")
        }
        val magnitude = abs(value.toLong())
        if (magnitude !in 1L..max.toLong()) throw CreatePeripheralException("gearshift magnitude must be in 1..$max")
        if (modifier !in setOf(-2, -1, 1, 2)) throw CreatePeripheralException("invalid gearshift speed modifier")
        if (!isIdle()) throw CreatePeripheralException("sequenced gearshift is already moving")

        val end = Instruction(SequencerInstructions.END)
        val next = listOf(Instruction(type, InstructionSpeedModifiers.getByModifier(modifier), magnitude.toInt()), end)
        if (instructions.size > next.size) throw CreatePeripheralException("clear the programmed gearshift before using RPC motion")
        val current = Instruction.serializeAll(instructions)
        val requested = Instruction.serializeAll(Vector(next))
        if (current == requested) {
            run(0) // The existing sequence already performs this operation; leave it untouched.
            return
        }
        val blank = instructions.isEmpty() || current == Instruction.serializeAll(Vector(listOf(end)))
        val owned = instructions.size == lastIssued.size && instructions.indices.all { instructions[it] === lastIssued[it] }
            && current == lastSnapshot
        if (!blank && !owned) throw CreatePeripheralException("clear the programmed gearshift before using RPC motion")

        val previous = instructions.toList()
        instructions.clear()
        instructions.addAll(next)
        try {
            run(0)
        } catch (failure: RuntimeException) {
            if (!isIdle()) {
                try { run(-1) }
                catch (stop: RuntimeException) { if (stop !== failure) failure.addSuppressed(stop) }
            }
            if (isIdle()) {
                instructions.clear()
                instructions.addAll(previous)
            }
            throw failure
        }
        lastIssued = next
        lastSnapshot = requested
    }
}
