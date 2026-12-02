package org.mavriksc.messin.collatz

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BufferedWindowAnalysisTest {
    @Test
    fun `all concrete steps project into the local branches`() {
        // All windows, both upper boundary bits, and all 4-bit lower suffixes.
        for (bits in 0..0xFFFF) {
            val branches = branchBufferedWindow(BufferedCollatzWindow(bits))
            for (high in 0..1) for (suffix in 0..15) {
                val n = (high.toLong() shl 20) or (bits.toLong() shl 4) or suffix.toLong()
                val next = if (n and 1L == 0L) n / 2 else 3 * n + 1
                val projected = ((next ushr 4) and 0xFFFF).toInt()
                assertTrue(branches.any {
                    it.hypotheticalOnesBit == (suffix and 1) && it.destination.bits == projected
                }, "n=$n")
            }
        }
    }

    @Test
    fun `buffers feed core and carry can cross the low buffer`() {
        val source = BufferedCollatzWindow(0x1AB8)
        assertEquals("0001|10101011|1000", source.toString())
        assertEquals(setOf(0xD5), branchBufferedWindow(source).filter { it.hypotheticalOnesBit == 0 }
            .map { it.destination.core }.toSet())
        assertEquals(setOf(0, 1), branchBufferedWindow(BufferedCollatzWindow(5))
            .filter { it.hypotheticalOnesBit == 1 }.map { it.destination.core }.toSet())
    }

    @Test
    fun `initial contexts preserve the core and layers merge destinations`() {
        val layers = analyzeBufferedCore(85, 2).toList()
        assertEquals(256, layers.first().windows.size)
        assertEquals(setOf(85), layers.first().cores)
        assertEquals(listOf(0, 1, 2), layers.map { it.step })
        assertEquals(layers[1].windows.flatMap { branchBufferedWindow(it).map { b -> b.destination } }.toSet(),
            layers[2].windows)
    }
}
