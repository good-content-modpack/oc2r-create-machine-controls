package com.goodcontent.oc2rmachinecontrols.compat.adapters.kinetics

import com.goodcontent.oc2rmachinecontrols.compat.errors.CreatePeripheralException
import com.simibubi.create.content.kinetics.transmission.sequencer.Instruction
import com.simibubi.create.content.kinetics.transmission.sequencer.SequencerInstructions
import java.util.Vector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.fail

class GearshiftProgramTest {
    @Test fun rejectedArgumentsCannotClearSavedInstructions() {
        val program = GearshiftProgram()
        val instructions = Instruction.createDefault()
        val original = instructions.toList()
        for ((type, maximum) in listOf(SequencerInstructions.TURN_ANGLE to 360, SequencerInstructions.TURN_DISTANCE to 128)) {
            for ((value, modifier) in listOf(Int.MIN_VALUE to 1, (maximum + 1) to 1, 0 to 1, 1 to 3, 1 to 0)) {
                assertFailsWith<CreatePeripheralException> {
                    program.start(instructions, { true }, { fail("Invalid instruction ran") }, type, value, modifier)
                }
                assertEquals(original, instructions)
            }
        }
    }

    @Test fun nativeProgramIsNeverReplacedAndExactMatchCanRunUnchanged() {
        val program = GearshiftProgram()
        val instructions = Instruction.createDefault()
        val original = Instruction.serializeAll(instructions)
        val originalFirst = instructions.first()
        assertFailsWith<CreatePeripheralException> {
            program.start(instructions, { true }, { fail("Overwrote native rotation") }, SequencerInstructions.TURN_DISTANCE, 5, 1)
        }
        assertEquals(original, Instruction.serializeAll(instructions))
        val run = mutableListOf<Int>()
        program.start(instructions, { true }, { run += it }, SequencerInstructions.TURN_ANGLE, 90, 1)
        assertSame(originalFirst, instructions.first())
        assertEquals(original, Instruction.serializeAll(instructions))
        assertEquals(listOf(0), run)
    }

    @Test fun busyAndInterruptedAttemptsDoNotReplaceTheCurrentSequence() {
        val program = GearshiftProgram()
        val instructions = Vector(listOf(Instruction(SequencerInstructions.END)))
        program.start(instructions, { true }, {}, SequencerInstructions.TURN_ANGLE, 360, -2)
        val active = Instruction.serializeAll(instructions)
        assertFailsWith<CreatePeripheralException> {
            program.start(instructions, { false }, { fail("Replaced running rotation") }, SequencerInstructions.TURN_DISTANCE, 128, 1)
        }
        assertEquals(active, Instruction.serializeAll(instructions))
        val failure = IllegalStateException("start failed")
        assertSame(failure, assertFailsWith<IllegalStateException> {
            program.start(instructions, { true }, { throw failure }, SequencerInstructions.TURN_DISTANCE, 128, 1)
        })
        assertEquals(active, Instruction.serializeAll(instructions))
        val run = mutableListOf<Int>()
        program.start(instructions, { true }, { run += it }, SequencerInstructions.TURN_DISTANCE, 128, 1)
        assertEquals(listOf(0), run)
    }
}
