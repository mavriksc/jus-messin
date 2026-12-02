package org.mavriksc.messin.collatz

import java.math.BigInteger
import kotlin.random.Random

/**
 * Mutable nonnegative integer, packed into little-endian unsigned 64-bit words.
 * LongArray avoids the boxed Long objects of Array<Long>. Arithmetic uses the
 * words directly; BigInteger is only an import/export format.
 *
 * The range is 0..2^(64 * maxWords)-1. MAX_WORDS follows OpenJDK's conservative
 * soft array limit, not a guarantee that the JVM/heap can allocate that array.
 * At that ceiling the payload alone is nearly 16 GiB (137,438,952,896 bits).
 * Allocations grow on demand. Use a smaller maxWords to bound experiments.
 * Capacity overflow throws ArithmeticException before changing the value;
 * invalid constructor arguments throw IllegalArgumentException.
 * Instances are mutable and are not thread-safe.
 */
class CollatzInteger private constructor(
    private var words: LongArray,
    private var usedWords: Int,
    val maxWords: Int
) {
    constructor(value: BigInteger, maxWords: Int = MAX_WORDS) :
        this(importWords(value, maxWords), maxOf(1, ((value.bitLength().toLong() + 63) / 64).toInt()), maxWords)

    constructor(value: Long = 0, maxWords: Int = MAX_WORDS) : this(BigInteger.valueOf(value), maxWords)

    val maxBitLength: Long get() = maxWords.toLong() * 64
    val bitLength: Long
        get() = if (isZero) 0 else (usedWords - 1).toLong() * 64 +
            64 - java.lang.Long.numberOfLeadingZeros(words[usedWords - 1])
    val isZero: Boolean get() = usedWords == 1 && words[0] == 0L
    val isOdd: Boolean get() = words[0] and 1L != 0L

    /** Exactly one set bit: the Collatz halving path to 1 (including 1 itself). */
    fun isPowerOfTwo(): Boolean {
        if (java.lang.Long.bitCount(words[usedWords - 1]) != 1) return false
        for (index in 0 until usedWords - 1) {
            if (words[index] != 0L) return false
        }
        return true
    }

    fun copy(): CollatzInteger = CollatzInteger(words.copyOf(usedWords), usedWords, maxWords)

    /** Adds other into this value; self-addition is supported. */
    fun addInPlace(other: CollatzInteger): CollatzInteger {
        val count = maxOf(usedWords, other.usedWords)
        checkFits(count.toLong() * 64)
        // At the ceiling, determine overflow before mutating any words.
        if (count == maxWords && addWords(other, count, false) != 0UL) overflow()
        ensureCapacity(minOf(count.toLong() + 1, maxWords.toLong()).toInt())
        val carry = addWords(other, count, true)
        usedWords = count
        if (carry != 0UL) words[usedWords++] = carry.toLong()
        return this
    }

    private fun addWords(otherValue: CollatzInteger, count: Int, write: Boolean): ULong {
        var carry = 0UL
        for (index in 0 until count) {
            val current = if (index < usedWords) words[index].toULong() else 0UL
            val other = if (index < otherValue.usedWords) otherValue.words[index].toULong() else 0UL
            val partial = current + other
            val sum = partial + carry
            carry = if (partial !in current..sum) 1UL else 0UL
            if (write) words[index] = sum.toLong()
        }
        return carry
    }

    fun shiftLeftInPlace(bitCount: Long): CollatzInteger {
        require(bitCount >= 0) { "Shift count must be nonnegative." }
        if (isZero || bitCount == 0L) return this
        // Subtract first so even Long.MAX_VALUE cannot overflow the size check.
        if (bitCount > maxBitLength - bitLength) overflow()
        val resultBits = bitLength + bitCount
        val count = ((resultBits + 63) / 64).toInt()
        val wordShift = (bitCount / 64).toInt()
        val shift = (bitCount % 64).toInt()
        ensureCapacity(count)
        // Descend so every source word is read before it is overwritten.
        for (destination in count - 1 downTo 0) {
            val source = destination - wordShift
            var word = if (source in 0 until usedWords) words[source] shl shift else 0L
            if (shift != 0 && source - 1 in 0 until usedWords) {
                word = word or (words[source - 1] ushr (64 - shift))
            }
            words[destination] = word
        }
        usedWords = count
        return this
    }

    fun shiftRightInPlace(bitCount: Long): CollatzInteger {
        require(bitCount >= 0) { "Shift count must be nonnegative." }
        if (bitCount == 0L) return this
        if (bitCount >= bitLength) {
            words[0] = 0
            usedWords = 1
            return this
        }
        val wordShift = (bitCount / 64).toInt()
        val shift = (bitCount % 64).toInt()
        val count = usedWords - wordShift
        for (destination in 0 until count) {
            val source = destination + wordShift
            var word = words[source] ushr shift
            // JVM shifts mask the distance to 0..63, so 64 needs this guard.
            if (shift != 0 && source + 1 < usedWords) {
                word = word or (words[source + 1] shl (64 - shift))
            }
            words[destination] = word
        }
        usedWords = count
        normalize()
        return this
    }

    /** Fuses n + (n << 1) + 1 without allocating another large integer. */
    fun threeTimesPlusOneInPlace(): CollatzInteger {
        if (usedWords == maxWords && tripleWords(false) != 0UL) overflow()
        ensureCapacity(minOf(usedWords.toLong() + 1, maxWords.toLong()).toInt())
        val high = tripleWords(true)
        if (high != 0UL) words[usedWords++] = high.toLong()
        return this
    }

    private fun tripleWords(write: Boolean): ULong {
        var shiftedBit = 0UL
        var carry = 1UL
        for (index in 0 until usedWords) {
            val current = words[index].toULong()
            val other = (current shl 1) or shiftedBit
            val partial = current + other
            val sum = partial + carry
            carry = if (partial !in current..sum) 1UL else 0UL
            shiftedBit = current shr 63
            if (write) words[index] = sum.toLong()
        }
        return shiftedBit + carry
    }

    /** Zero has no finite valuation; returns 0 for zero by convention. */
    fun trailingZeroBits(): Long {
        if (isZero) return 0
        var index = 0
        while (words[index] == 0L) index++
        return index.toLong() * 64 + java.lang.Long.numberOfTrailingZeros(words[index])
    }

    /** Odd n uses 3n+1, then strips twos; even n only strips twos. Returns shifts. */
    fun acceleratedStepInPlace(): Long {
        require(!isZero) { "Collatz steps require a positive value." }
        if (isOdd) threeTimesPlusOneInPlace()
        val cancelled = trailingZeroBits()
        shiftRightInPlace(cancelled)
        return cancelled
    }

    /** Export is limited by Java BigInteger's smaller, Int-sized bit range. */
    fun toBigInteger(): BigInteger {
        if (bitLength > Int.MAX_VALUE.toLong()) {
            throw ArithmeticException("Value exceeds Java BigInteger's supported bit range.")
        }
        val bytes = ByteArray(maxOf(1, ((bitLength + 7) / 8).toInt()))
        for (index in bytes.indices) {
            bytes[bytes.lastIndex - index] = (words[index / 8] ushr ((index % 8) * 8)).toByte()
        }
        return BigInteger(1, bytes)
    }

    override fun toString(): String = toBigInteger().toString()

    private fun normalize() {
        while (usedWords > 1 && words[usedWords - 1] == 0L) usedWords--
    }

    private fun checkFits(bits: Long) {
        if (bits > maxBitLength) overflow()
    }

    private fun overflow(): Nothing = throw ArithmeticException("Value exceeds $maxBitLength bits ($maxWords words).")

    private fun ensureCapacity(required: Int) {
        if (required <= words.size) return
        val grown = maxOf(required.toLong(), words.size.toLong() * 2).coerceAtMost(maxWords.toLong())
        words = words.copyOf(grown.toInt())
    }

    companion object {
        const val MAX_WORDS: Int = Int.MAX_VALUE - 8
        const val MAX_BIT_LENGTH: Long = MAX_WORDS.toLong() * 64

        private fun importWords(value: BigInteger, maxWords: Int): LongArray {
            require(maxWords in 1..MAX_WORDS) { "maxWords must be in 1..$MAX_WORDS." }
            require(value.signum() >= 0) { "CollatzInteger requires a nonnegative value." }
            require(value.bitLength().toLong() <= maxWords.toLong() * 64) {
                "Constructor value exceeds ${maxWords.toLong() * 64} bits ($maxWords words)."
            }
            val words = LongArray(maxOf(1, ((value.bitLength().toLong() + 63) / 64).toInt()))
            val bytes = value.toByteArray()
            val magnitudeBytes = (value.bitLength().toLong() + 7) / 8
            for (index in 0 until magnitudeBytes.toInt()) {
                words[index / 8] = words[index / 8] or
                    ((bytes[bytes.lastIndex - index].toLong() and 255) shl ((index % 8) * 8))
            }
            return words
        }
    }
}



fun main() {
    val n = CollatzInteger(randBigInteger(), maxWords = 2048)
    println("Starting Collatz calculation with ${n.bitLength} bits")
    var steps = 0L
    val started = System.nanoTime()
    do {
        // if (steps % 100L == 0L) println(n.toBigInteger())
        n.acceleratedStepInPlace()
        steps++
    } while (!n.isPowerOfTwo())
    val elapsedMillis = (System.nanoTime() - started) / 1_000_000
    println("Reached the power-of-two line: n=$n, steps=$steps, elapsed=${elapsedMillis}ms")
}


fun randBigInteger(): BigInteger {
    // Generate 1024 binary words; concatenated decimal words can exceed that size.
    return BigInteger(1, Random.nextBytes(1024 * Long.SIZE_BYTES)).setBit(0)
}
