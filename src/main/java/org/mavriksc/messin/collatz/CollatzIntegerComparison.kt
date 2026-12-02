package org.mavriksc.messin.collatz

import java.math.BigInteger
import java.util.Locale
import java.util.Random
import kotlinx.coroutines.runBlocking

private data class CollatzTiming(val nanos: Long, val steps: Long, val finalValue: BigInteger)

private fun timeArray(value: CollatzInteger): CollatzTiming {
    var steps = 0L
    val started = System.nanoTime()
    while (!value.isPowerOfTwo()) {
        value.acceleratedStepInPlace()
        steps++
    }
    val elapsed = System.nanoTime() - started
    return CollatzTiming(elapsed, steps, value.toBigInteger())
}

private suspend fun timeLinked(value: LinkedCollatzInteger): CollatzTiming {
    var steps = 0L
    val started = System.nanoTime()
    while (!value.isPowerOfTwo()) {
        value.acceleratedStepChunkedInPlace()
        steps++
    }
    val elapsed = System.nanoTime() - started
    return CollatzTiming(elapsed, steps, value.toBigInteger())
}

/** Informal single-JVM comparison; excludes construction, conversion, and logging. */
fun main(args: Array<String>) = runBlocking {
    val bits = args.getOrNull(0)?.toInt() ?: (65_536 * 2)
    val randomSeed = args.getOrNull(1)?.toLong() ?: 20261126L
    val rounds = args.getOrNull(2)?.toInt() ?: 1
    val warmups = args.getOrNull(3)?.toInt() ?: 0
    require(bits > 0 && rounds > 0 && warmups >= 0) {
        "Usage: [positive bit length] [random seed] [positive rounds] [nonnegative warmups]"
    }
    // One immutable starting value, reused for both implementations and all rounds.
    val seed = BigInteger(bits, Random(randomSeed)).setBit(bits - 1).setBit(0)
    println("Same seed: $bits bits, random seed=$randomSeed, warmups=$warmups, measured rounds=$rounds")
    println("Linked implementation: chunked, logical processors=${Runtime.getRuntime().availableProcessors()}")
    val arrayTimes = mutableListOf<Long>()
    val linkedTimes = mutableListOf<Long>()

    suspend fun runRound(round: Int, measured: Boolean) {
        // Allocate both representations before starting either clock.
        val array = CollatzInteger(seed)
        val linked = LinkedCollatzInteger(seed)
        val arrayResult: CollatzTiming
        val linkedResult: CollatzTiming
        // Alternate order to reduce a consistent first-run advantage.
        if (round % 2 == 0) {
            arrayResult = timeArray(array)
            linkedResult = timeLinked(linked)
        } else {
            linkedResult = timeLinked(linked)
            arrayResult = timeArray(array)
        }
        check(arrayResult.steps == linkedResult.steps && arrayResult.finalValue == linkedResult.finalValue) {
            "Implementations disagree: array=$arrayResult, linked=$linkedResult"
        }
        if (measured) {
            arrayTimes.add(arrayResult.nanos)
            linkedTimes.add(linkedResult.nanos)
            println(
                "Round ${arrayTimes.size}: array=${milliseconds(arrayResult.nanos)} ms, " +
                        "linked=${milliseconds(linkedResult.nanos)} ms, " +
                        "steps=${arrayResult.steps}, final=${arrayResult.finalValue}"
            )
        }
    }

    repeat(warmups) { runRound(it, false) }
    repeat(rounds) { runRound(it, true) }
    fun median(times: List<Long>): Double {
        val sorted = times.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle].toDouble()
        else sorted[middle - 1] / 2.0 + sorted[middle] / 2.0
    }

    val arrayMedian = median(arrayTimes)
    val linkedMedian = median(linkedTimes)
    println(
        String.format(
            Locale.ROOT, "Median: array=%.3f ms, linked=%.3f ms, linked/array=%.2fx",
            arrayMedian / 1_000_000, linkedMedian / 1_000_000, linkedMedian / arrayMedian
        )
    )
}

private fun milliseconds(nanos: Long): String = String.format(Locale.ROOT, "%.3f", nanos / 1_000_000.0)
