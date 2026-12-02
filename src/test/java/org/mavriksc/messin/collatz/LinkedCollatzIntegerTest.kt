package org.mavriksc.messin.collatz

import java.math.BigInteger
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LinkedCollatzIntegerTest {
    private val one = BigInteger.ONE

    @Test
    fun `streaming words preserve unsigned values and normalize both ends`() {
        assertEquals(BigInteger.ZERO, LinkedCollatzInteger.fromWords(emptySequence()).toBigInteger())
        assertEquals(BigInteger.ZERO, LinkedCollatzInteger.fromWords(sequenceOf(0, 0, 0)).toBigInteger())
        val value = LinkedCollatzInteger.fromWords(sequenceOf(-1L, 0L, Long.MIN_VALUE, 0L))
        val expected = one.shiftLeft(191).add(one.shiftLeft(64).subtract(one))
        assertEquals(expected, value.toBigInteger())
        assertEquals(listOf(-1L, 0L, Long.MIN_VALUE), value.words().toList())
        val copy = value.copy()
        value.shiftRightInPlace(128)
        assertEquals(one.shiftLeft(63), value.toBigInteger())
        assertTrue(value.isPowerOfTwo())
        assertEquals(expected, copy.toBigInteger())
        assertEquals(one.shiftLeft(63).add(one), value.addInPlace(LinkedCollatzInteger(1)).toBigInteger())
        assertFailsWith<IllegalArgumentException> { LinkedCollatzInteger(-1) }
    }

    @Test
    fun `neighbor messages match BigInteger across boundaries`() {
        val random = Random(20261126)
        val values = listOf(BigInteger.ZERO, one, one.shiftLeft(63), one.shiftLeft(64).subtract(one),
            one.shiftLeft(320).subtract(one)) + List(100) { BigInteger(512, random) }
        for (value in values) {
            val linked = LinkedCollatzInteger(value)
            assertEquals(value, linked.toBigInteger())
            assertEquals(BigInteger.valueOf(value.bitLength().toLong()), linked.bitLength)
            for (shift in listOf(0L, 1L, 2L, 63L, 64L, 65L, 127L, 128L, 129L, 1024L)) {
                assertEquals(value.shiftLeft(shift.toInt()), linked.copy().shiftLeftInPlace(shift).toBigInteger())
                assertEquals(value.shiftRight(shift.toInt()), linked.copy().shiftRightInPlace(shift).toBigInteger())
            }
            val other = BigInteger(600, random)
            val operand = LinkedCollatzInteger(other)
            assertEquals(value.add(other), linked.copy().addInPlace(operand).toBigInteger())
            assertEquals(other, operand.toBigInteger())
            val self = linked.copy()
            assertEquals(value.shiftLeft(1), self.addInPlace(self).toBigInteger())
            assertEquals(value.multiply(BigInteger.valueOf(3)).add(one),
                linked.copy().threeTimesPlusOneInPlace().toBigInteger())
            assertEquals(value.signum() > 0 && value.bitCount() == 1, linked.isPowerOfTwo())
        }
    }

    @Test
    fun `long carry chains grow the list and right shifts clear it`() {
        val number = LinkedCollatzInteger.fromWords(generateSequence { -1L }.take(4096))
        number.addInPlace(LinkedCollatzInteger(1))
        assertTrue(number.isPowerOfTwo())
        assertEquals(BigInteger.valueOf(4096L * 64), number.trailingZeroBits())
        assertEquals(BigInteger.valueOf(4096L * 64 + 1), number.bitLength)
        number.shiftRightInPlace(Long.MAX_VALUE)
        assertEquals(listOf(0L), number.words().toList())
        assertFalse(number.isPowerOfTwo())
        assertEquals(one, number.threeTimesPlusOneInPlace().toBigInteger())
        assertEquals(one.shiftLeft(65), number.shiftLeftInPlace(65).toBigInteger())
        assertEquals(BigInteger.ZERO, LinkedCollatzInteger(0).shiftLeftInPlace(Long.MAX_VALUE).toBigInteger())
        assertFailsWith<IllegalArgumentException> { number.shiftLeftInPlace(-1) }
        assertFailsWith<IllegalArgumentException> { number.shiftRightInPlace(-1) }
    }

    @Test
    fun `mixed operations consume all pending carry messages`() {
        val random = Random(42)
        var expected = one
        val actual = LinkedCollatzInteger(1)
        repeat(1500) {
            val shift = random.nextInt(130)
            when (random.nextInt(4)) {
                0 -> { expected = expected.shiftLeft(shift); actual.shiftLeftInPlace(shift.toLong()) }
                1 -> { expected = expected.shiftRight(shift); actual.shiftRightInPlace(shift.toLong()) }
                2 -> {
                    val other = BigInteger(130, random)
                    expected = expected.add(other)
                    actual.addInPlace(LinkedCollatzInteger(other))
                }
                else -> {
                    expected = expected.multiply(BigInteger.valueOf(3)).add(one)
                    actual.threeTimesPlusOneInPlace()
                }
            }
            assertEquals(expected, actual.toBigInteger(), "operation $it")
        }
    }

    @Test
    fun `Collatz steps handle cancellation through multiple neighbors`() {
        val random = Random(27)
        val seeds = listOf(one, BigInteger.valueOf(27), one.shiftLeft(256),
            one.shiftLeft(256).subtract(one).divide(BigInteger.valueOf(3))) + List(20) { BigInteger(300, random).add(one) }
        for (seed in seeds) {
            var expected = seed
            val actual = LinkedCollatzInteger(seed)
            repeat(150) {
                val raw = if (expected.testBit(0)) expected.multiply(BigInteger.valueOf(3)).add(one) else expected
                val shifts = raw.lowestSetBit
                expected = raw.shiftRight(shifts)
                assertEquals(BigInteger.valueOf(shifts.toLong()), actual.acceleratedStepInPlace())
                assertEquals(expected, actual.toBigInteger())
                assertEquals(BigInteger.valueOf(expected.lowestSetBit.toLong()), actual.trailingZeroBits())
            }
        }
        assertEquals(BigInteger.ZERO, LinkedCollatzInteger(0).trailingZeroBits())
        assertFailsWith<IllegalArgumentException> { LinkedCollatzInteger(0).acceleratedStepInPlace() }
    }
}
