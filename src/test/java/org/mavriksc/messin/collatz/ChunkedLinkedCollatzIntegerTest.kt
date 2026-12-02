package org.mavriksc.messin.collatz

import java.math.BigInteger
import java.util.Random
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ChunkedLinkedCollatzIntegerTest {
    private val one = BigInteger.ONE

    @Test
    fun `channel carries match BigInteger across chunks in both directions`() = runBlocking {
        withTimeout(20_000) {
            val random = Random(42)
            val inputs = listOf(BigInteger.ZERO, one, one.shiftLeft(63), one.shiftLeft(256).subtract(one),
                one.shiftLeft(256).subtract(one).divide(BigInteger.valueOf(3))) +
                List(12) { BigInteger(384, random) }
            for (workers in listOf(1, 2, 3, 8)) for (input in inputs) {
                assertEquals(input.multiply(BigInteger.valueOf(3)).add(one),
                    LinkedCollatzInteger(input).threeTimesPlusOneChunkedInPlace(workers).toBigInteger())
                for (shift in listOf(1L, 63L, 64L, 65L, 129L, 1024L)) {
                    assertEquals(input.shiftLeft(shift.toInt()),
                        LinkedCollatzInteger(input).shiftLeftChunkedInPlace(shift, workers).toBigInteger())
                    assertEquals(input.shiftRight(shift.toInt()),
                        LinkedCollatzInteger(input).shiftRightChunkedInPlace(shift, workers).toBigInteger())
                }
            }
        }
    }

    @Test
    fun `partition caches survive growth contraction and alternating scalar operations`() = runBlocking {
        withTimeout(20_000) {
            val random = Random(27)
            val value = LinkedCollatzInteger(one.shiftLeft(512).subtract(one))
            var expected = value.toBigInteger()
            repeat(240) { index ->
                val workers = 2 + index % 4
                val shift = random.nextInt(130)
                when (index % 5) {
                    0 -> {
                        expected = expected.shiftLeft(shift)
                        value.shiftLeftChunkedInPlace(shift.toLong(), workers)
                    }
                    1 -> {
                        expected = expected.shiftRight(shift)
                        value.shiftRightChunkedInPlace(shift.toLong(), workers)
                    }
                    2 -> {
                        expected = expected.multiply(BigInteger.valueOf(3)).add(one)
                        value.threeTimesPlusOneChunkedInPlace(workers)
                    }
                    3 -> {
                        expected = expected.add(one.shiftLeft(640))
                        value.addInPlace(LinkedCollatzInteger(one.shiftLeft(640)))
                    }
                    else -> {
                        expected = expected.shiftRight(65)
                        value.shiftRightInPlace(65)
                    }
                }
                assertEquals(expected, value.toBigInteger(), "operation $index")
            }
        }
    }

    @Test
    fun `chunked Collatz steps agree with scalar including long cancellation`() = runBlocking<Unit> {
        withTimeout(20_000) {
            for (input in listOf(one, BigInteger.valueOf(27), one.shiftLeft(256),
                one.shiftLeft(256).subtract(one).divide(BigInteger.valueOf(3)))) {
                val scalar = LinkedCollatzInteger(input)
                val parallel = scalar.copy()
                repeat(100) {
                    assertEquals(scalar.acceleratedStepInPlace(), parallel.acceleratedStepChunkedInPlace(4))
                    assertEquals(scalar.toBigInteger(), parallel.toBigInteger())
                }
            }
            val nodes = LinkedCollatzInteger(one.shiftLeft(255).subtract(one))
            nodes.threeTimesPlusOneChunkedInPlace(3)
            assertEquals(3, nodes.lastChunkCount)
            assertFailsWith<IllegalArgumentException> { nodes.threeTimesPlusOneChunkedInPlace(0) }
            assertFailsWith<IllegalArgumentException> { nodes.shiftLeftChunkedInPlace(-1) }
            assertFailsWith<IllegalArgumentException> { nodes.shiftRightChunkedInPlace(-1) }
            assertFailsWith<IllegalArgumentException> { LinkedCollatzInteger(0).acceleratedStepChunkedInPlace() }
        }
    }
}
