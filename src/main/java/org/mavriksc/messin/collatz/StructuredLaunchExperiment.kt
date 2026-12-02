package org.mavriksc.messin.collatz

import java.io.File
import java.math.BigInteger
import java.security.MessageDigest
import java.util.Random

/** Structured launch experiments; all trajectory arithmetic uses CollatzInteger's LongArray. */
object StructuredLaunchExperiment {
    private val one = BigInteger.ONE

    fun seed(name: String, bits: Int, randomSeed: Long = 20261127): BigInteger {
        require(bits >= 16)
        val random = Random(randomSeed)
        fun lowOnes(count: Int) = one.shiftLeft(count).subtract(one)
        fun gap(percent: Int): BigInteger {
            val ones = bits * percent / 100
            return one.shiftLeft(bits - 1).or(lowOnes(ones - 1))
        }
        fun recordGap(hex: String, protectedBits: Int): BigInteger {
            val suffix = BigInteger(hex, 16)
            val run = bits / 4 - suffix.bitCount() - 1
            require(run > 0 && protectedBits + run < bits - 1)
            // A+1 matching low bits preserve all valuations in a prefix removing A bits.
            return one.shiftLeft(bits - 1).or(lowOnes(run).shiftLeft(protectedBits)).or(suffix)
        }
        return when (name) {
            "all-ones" -> lowOnes(bits)
            "gap-20" -> gap(20)
            "gap-25" -> gap(25)
            "gap-30" -> gap(30)
            "record-4-gap25" -> recordGap("444441b", 187) // 117 steps, 186 shifts in saved scan.
            "record-c-gap25" -> recordGap("cccc67", 288) // 181 steps, 287 shifts in saved scan.
            "split-25" -> {
                val ones = bits / 4
                val tail = ones / 2
                lowOnes(ones - tail).shiftLeft(bits - (ones - tail)).or(lowOnes(tail))
            }
            "dispersed-25" -> {
                // Fixed Hamming weight, with the leading and trailing bits set.
                val positions = IntArray(bits - 2) { it + 1 }
                val bytes = ByteArray((bits + 7) / 8)
                fun set(bit: Int) {
                    val index = bytes.lastIndex - bit / 8
                    bytes[index] = (bytes[index].toInt() or (1 shl (bit % 8))).toByte()
                }
                set(0)
                set(bits - 1)
                repeat(bits / 4 - 2) { index ->
                    val chosen = index + random.nextInt(positions.size - index)
                    val position = positions[chosen]
                    positions[chosen] = positions[index]
                    set(position)
                }
                BigInteger(1, bytes)
            }
            "random-50" -> BigInteger(bits, random).setBit(bits - 1).setBit(0)
            "repeat-c67" -> {
                val hex = "c".repeat((bits + 3) / 4 - 2) + "67"
                BigInteger(hex, 16).and(lowOnes(bits)).setBit(bits - 1)
            }
            else -> error("Unknown family: $name")
        }
    }

    val families = listOf("gap-20", "gap-25", "gap-30", "split-25", "dispersed-25",
        "random-50", "repeat-c67", "all-ones", "record-4-gap25", "record-c-gap25")

    @JvmStatic
    fun main(args: Array<String>) {
        val words = args.getOrNull(0)?.toInt() ?: 10_000
        val limit = args.getOrNull(1)?.toInt() ?: 400_000
        val output = File(args.getOrNull(2) ?: "collatz-out/profiled-launch-10000-words")
        val selected = args.getOrNull(3)?.split(',') ?: listOf("record-4-gap25", "record-c-gap25")
        val mode = args.getOrNull(4) ?: "window"
        require(mode in listOf("descent", "window", "resolve"))
        require(words in 1..1_000_000 && limit > 0)
        require(selected.all { it in families })
        val bits = Math.multiplyExact(words, 64)
        output.mkdirs()
        File(output, "summary.csv").bufferedWriter().use { summary ->
            summary.appendLine("family,initial_words,initial_bits,initial_ones,initial_density,steps,status,first_below_step,peak_odd_bits,first_peak_step,final_bits,total_shifts,mean_shifts,max_shifts,longest_single_shift_run,longest_single_shift_start,elapsed_ms,seed_sha256")
            for (name in selected) {
                val initial = seed(name, bits)
                val digest = MessageDigest.getInstance("SHA-256").digest(initial.toByteArray())
                    .joinToString("") { "%02x".format(it.toInt() and 255) }
                File(output, "$name.seed.hex").writeText(initial.toString(16) + "\n")
                // At most two new bits per odd step, with spare capacity for 3n+1.
                val maxWords = ((bits.toLong() + 2L * limit + 127) / 64).toInt()
                val value = CollatzInteger(initial, maxWords)
                var peakBits = value.bitLength
                var peakStep = 0
                var firstBelow: Int? = null
                var totalShifts = 0L
                var maxShifts = 0L
                var singleRun = 0
                var longestRun = 0
                var longestRunStart = 0
                var steps = 0
                var status = "step_limit"
                val histogram = sortedMapOf<Long, Long>()
                val started = System.nanoTime()
                File(output, "$name.samples.csv").bufferedWriter().use { samples ->
                    samples.appendLine("step,bits,ones,density,peak_odd_bits,total_shifts,mean_shifts,low_third_density,middle_third_density,high_third_density,trailing_ones")
                    fun sample() {
                        val snapshot = value.toBigInteger()
                        val ones = snapshot.bitCount()
                        val width = snapshot.bitLength()
                        val third = width / 3
                        fun regionDensity(offset: Int, length: Int): Double =
                            if (length == 0) 0.0 else snapshot.shiftRight(offset)
                                .and(one.shiftLeft(length).subtract(one)).bitCount().toDouble() / length
                        samples.appendLine("$steps,$width,$ones,${ones.toDouble() / width},$peakBits,$totalShifts,${if (steps == 0) 0.0 else totalShifts.toDouble() / steps}," +
                            "${regionDensity(0, third)},${regionDensity(third, third)},${regionDensity(2 * third, width - 2 * third)},${snapshot.add(one).lowestSetBit}")
                    }
                    sample()
                    while (steps < limit) {
                        val shifts = value.acceleratedStepInPlace()
                        steps++
                        totalShifts += shifts
                        histogram[shifts] = (histogram[shifts] ?: 0) + 1
                        maxShifts = maxOf(maxShifts, shifts)
                        singleRun = if (shifts == 1L) singleRun + 1 else 0
                        if (singleRun > longestRun) {
                            longestRun = singleRun
                            longestRunStart = steps - singleRun + 1
                        }
                        if (value.bitLength > peakBits) {
                            peakBits = value.bitLength
                            peakStep = steps
                        }
                        if (firstBelow == null && (value.bitLength < bits ||
                                (value.bitLength == bits.toLong() && value.toBigInteger() < initial))) {
                            firstBelow = steps
                        }
                        if (value.isPowerOfTwo()) {
                            // Every seed and accelerated destination is odd, so this is exactly 1.
                            status = "reached_one"
                        } else if (firstBelow != null && mode == "descent") {
                            status = "below_start"
                        }
                        if (steps <= 512 || steps % 10_000 == 0 || steps == limit || status != "step_limit") sample()
                        if (steps % 100_000 == 0) {
                            samples.flush()
                            println("$name step=$steps bits=${value.bitLength} peak=$peakBits")
                        }
                        if (status != "step_limit") break
                    }
                }
                val elapsed = (System.nanoTime() - started) / 1_000_000
                File(output, "$name.final.hex").writeText(value.toBigInteger().toString(16) + "\n")
                File(output, "$name.cancellations.csv").bufferedWriter().use { writer ->
                    writer.appendLine("shifts,count")
                    histogram.forEach { (shifts, count) -> writer.appendLine("$shifts,$count") }
                }
                summary.appendLine("$name,$words,$bits,${initial.bitCount()},${initial.bitCount().toDouble()/bits},$steps,$status,${firstBelow ?: ""},$peakBits,$peakStep,${value.bitLength},$totalShifts,${totalShifts.toDouble()/steps},$maxShifts,$longestRun,$longestRunStart,$elapsed,$digest")
                summary.flush()
                println("FINISHED $name: $status steps=$steps firstBelow=$firstBelow peak=$peakBits final=${value.bitLength} elapsed=${elapsed}ms")
            }
        }
    }
}
