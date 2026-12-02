package org.mavriksc.messin.collatz

import java.math.BigInteger
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CollatzIntegerTest {
    private val one = BigInteger.ONE

    @Test
    fun `power of two identifies the halving path across word boundaries`() {
        assertFalse(CollatzInteger().isPowerOfTwo())
        for (bit in listOf(0, 1, 2, 63, 64, 65, 127, 128, 255, 1024)) {
            val power = one.shiftLeft(bit)
            assertTrue(CollatzInteger(power).isPowerOfTwo(), "2^$bit")
            assertFalse(CollatzInteger(power.setBit(bit + 1)).isPowerOfTwo())
            if (bit > 0) assertFalse(CollatzInteger(power.add(one)).isPowerOfTwo())
        }
        // Inactive storage may contain old set bits after a right shift.
        val value = CollatzInteger(one.shiftLeft(128).add(one))
        value.shiftRightInPlace(128)
        assertTrue(value.isPowerOfTwo())
        val path = CollatzInteger(27)
        var steps = 0
        while (!path.isPowerOfTwo() && steps < 100) {
            path.acceleratedStepInPlace()
            steps++
        }
        assertTrue(path.isPowerOfTwo())
        assertEquals(one, path.toBigInteger())
    }

    @Test
    fun `constructors enforce unsigned range and configured maximum`() {
        val maximum = one.shiftLeft(128).subtract(one)
        assertEquals(maximum, CollatzInteger(maximum, 2).toBigInteger())
        assertFailsWith<IllegalArgumentException> { CollatzInteger(maximum.add(one), 2) }
        assertFailsWith<IllegalArgumentException> { CollatzInteger(-1) }
        assertFailsWith<IllegalArgumentException> { CollatzInteger(0, 0) }
        assertFailsWith<IllegalArgumentException> { CollatzInteger(0, Int.MAX_VALUE) }
        assertEquals(137_438_952_896L, CollatzInteger.MAX_BIT_LENGTH)
        assertEquals(CollatzInteger.MAX_BIT_LENGTH, CollatzInteger().maxBitLength)
    }

    @Test
    fun `shifts and addition match BigInteger across word boundaries`() {
        val random = Random(20261126)
        val shifts = listOf(0L, 1L, 63L, 64L, 65L, 127L, 128L, 129L, 511L, 1024L)
        val values = listOf(BigInteger.ZERO, one, one.shiftLeft(63), one.shiftLeft(64).subtract(one),
            one.shiftLeft(192).subtract(one)) + List(120) { BigInteger(512, random) }
        for (value in values) {
            val number = CollatzInteger(value)
            assertEquals(value, number.toBigInteger())
            for (shift in shifts) {
                assertEquals(value.shiftLeft(shift.toInt()), number.copy().shiftLeftInPlace(shift).toBigInteger())
                assertEquals(value.shiftRight(shift.toInt()), number.copy().shiftRightInPlace(shift).toBigInteger())
            }
            val other = BigInteger(600, random)
            val operand = CollatzInteger(other)
            assertEquals(value.add(other), number.copy().addInPlace(operand).toBigInteger())
            assertEquals(other, operand.toBigInteger())
            val self = number.copy()
            assertEquals(value.shiftLeft(1), self.addInPlace(self).toBigInteger())
            assertEquals(value.multiply(BigInteger.valueOf(3)).add(one),
                number.copy().threeTimesPlusOneInPlace().toBigInteger())
        }
        val carryChain = CollatzInteger(one.shiftLeft(256).subtract(one))
        assertEquals(one.shiftLeft(256), carryChain.addInPlace(CollatzInteger(1)).toBigInteger())
    }

    @Test
    fun `overflow leaves the original value intact`() {
        val maximum = one.shiftLeft(128).subtract(one)
        val number = CollatzInteger(maximum, 2)
        assertFailsWith<ArithmeticException> { number.addInPlace(CollatzInteger(1)) }
        assertEquals(maximum, number.toBigInteger())
        assertFailsWith<ArithmeticException> { number.addInPlace(number) }
        assertEquals(maximum, number.toBigInteger())
        assertFailsWith<ArithmeticException> { number.threeTimesPlusOneInPlace() }
        assertEquals(maximum, number.toBigInteger())
        assertFailsWith<ArithmeticException> { number.shiftLeftInPlace(Long.MAX_VALUE) }
        assertEquals(maximum, number.toBigInteger())
        assertFailsWith<ArithmeticException> { number.addInPlace(CollatzInteger(one.shiftLeft(128))) }
        assertEquals(maximum, number.toBigInteger())
        assertFailsWith<IllegalArgumentException> { number.shiftRightInPlace(-1) }
        assertFailsWith<IllegalArgumentException> { number.shiftLeftInPlace(-1) }
        assertEquals(BigInteger.ZERO, number.shiftRightInPlace(Long.MAX_VALUE).toBigInteger())
        assertEquals(one, number.addInPlace(CollatzInteger(1)).toBigInteger())
        assertEquals(one.shiftLeft(127), number.shiftLeftInPlace(127).toBigInteger())
        assertFailsWith<ArithmeticException> { number.shiftLeftInPlace(1) }
    }

    @Test
    fun `operations at capacity allow exact fits and ignore stale words`() {
        val max = one.shiftLeft(64).subtract(one)
        val third = max.subtract(one).divide(BigInteger.valueOf(3))
        assertEquals(third.multiply(BigInteger.valueOf(3)).add(one),
            CollatzInteger(third, 1).threeTimesPlusOneInPlace().toBigInteger())
        assertEquals(max, CollatzInteger(max.subtract(one), 1).addInPlace(CollatzInteger(1)).toBigInteger())
        val number = CollatzInteger(one.shiftLeft(255).subtract(one))
        number.shiftRightInPlace(192)
        val expected = one.shiftLeft(63).subtract(one).add(one.shiftLeft(192))
        assertEquals(expected, number.addInPlace(CollatzInteger(one.shiftLeft(192))).toBigInteger())
        assertEquals(expected.shiftLeft(65), number.shiftLeftInPlace(65).toBigInteger())
        assertEquals(BigInteger.ZERO, CollatzInteger().shiftLeftInPlace(Long.MAX_VALUE).toBigInteger())
    }

    @Test
    fun `accelerated Collatz steps match BigInteger including long cancellations`() {
        val random = Random(27)
        val seeds = listOf(one, BigInteger.valueOf(27), one.shiftLeft(256),
            one.shiftLeft(256).subtract(one).divide(BigInteger.valueOf(3))) + List(30) { BigInteger(300, random).add(one) }
        for (seed in seeds) {
            var expected = seed
            val number = CollatzInteger(seed)
            repeat(150) {
                val raw = if (expected.testBit(0)) expected.multiply(BigInteger.valueOf(3)).add(one) else expected
                val cancelled = raw.lowestSetBit
                expected = raw.shiftRight(cancelled)
                assertEquals(cancelled.toLong(), number.acceleratedStepInPlace())
                assertEquals(expected, number.toBigInteger())
                assertEquals(expected.bitLength().toLong(), number.bitLength)
                assertEquals(expected.lowestSetBit.toLong(), number.trailingZeroBits())
            }
        }
        assertEquals(0L, CollatzInteger().trailingZeroBits())
        assertFailsWith<IllegalArgumentException> { CollatzInteger().acceleratedStepInPlace() }
    }
}
