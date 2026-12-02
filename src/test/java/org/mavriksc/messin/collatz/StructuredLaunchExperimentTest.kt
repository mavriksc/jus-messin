package org.mavriksc.messin.collatz

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StructuredLaunchExperimentTest {
    @Test
    fun `structured trajectories agree with independent BigInteger steps`() {
        for (bits in listOf(640, 1025)) {
            for (family in StructuredLaunchExperiment.families) {
                var reference = StructuredLaunchExperiment.seed(family, bits)
                assertEquals(bits, reference.bitLength())
                assertTrue(reference.testBit(0))
                val array = CollatzInteger(reference)
                repeat(300) {
                    val raw = reference.multiply(BigInteger.valueOf(3)).add(BigInteger.ONE)
                    val shifts = raw.lowestSetBit
                    reference = raw.shiftRight(shifts)
                    assertEquals(shifts.toLong(), array.acceleratedStepInPlace(), "$family at $bits bits")
                    assertEquals(reference, array.toBigInteger(), "$family at $bits bits")
                }
            }
        }
    }

    @Test
    fun `lifted record suffixes preserve entire measured cancellation prefixes`() {
        for ((family, hex, steps) in listOf(Triple("record-4-gap25", "444441b", 117),
            Triple("record-c-gap25", "cccc67", 181))) {
            var reference = BigInteger(hex, 16)
            val initial = StructuredLaunchExperiment.seed(family, 640)
            assertEquals(160, initial.bitCount())
            val array = CollatzInteger(initial)
            repeat(steps) {
                val raw = reference.multiply(BigInteger.valueOf(3)).add(BigInteger.ONE)
                assertEquals(raw.lowestSetBit.toLong(), array.acceleratedStepInPlace(), "$family at $it")
                reference = raw.shiftRight(raw.lowestSetBit)
            }
        }
    }

    @Test
    fun `sparse seeds have requested weight and exact forced launch length`() {
        val bits = 640
        for (percent in listOf(20, 25, 30)) {
            val seed = StructuredLaunchExperiment.seed("gap-$percent", bits)
            val weight = bits * percent / 100
            assertEquals(weight, seed.bitCount())
            val tail = weight - 1
            assertEquals(tail, seed.add(BigInteger.ONE).lowestSetBit)
            val array = CollatzInteger(seed)
            repeat(tail - 1) { assertEquals(1L, array.acceleratedStepInPlace()) }
            assertTrue(array.acceleratedStepInPlace() >= 2)
        }
        assertEquals(bits / 4, StructuredLaunchExperiment.seed("split-25", bits).bitCount())
        assertEquals(bits / 4, StructuredLaunchExperiment.seed("dispersed-25", bits).bitCount())
    }

    @Test
    fun `all ones launch matches closed form across word boundaries`() {
        val bits = 129
        val array = CollatzInteger(StructuredLaunchExperiment.seed("all-ones", bits))
        repeat(bits - 1) { assertEquals(1L, array.acceleratedStepInPlace()) }
        assertEquals(BigInteger.valueOf(3).pow(bits - 1).shiftLeft(1).subtract(BigInteger.ONE), array.toBigInteger())
        assertTrue(array.acceleratedStepInPlace() >= 2)
    }
}
