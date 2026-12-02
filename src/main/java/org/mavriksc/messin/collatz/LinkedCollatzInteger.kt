package org.mavriksc.messin.collatz

import java.math.BigInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking

/**
 * Mutable unsigned integer with one 64-bit word per doubly linked node.
 * There is no array, fixed capacity, or Int-sized node count in the arithmetic.
 * Growth is limited by available memory. Shift distances are Long per call;
 * repeated operations can grow beyond that many total bits.
 *
 * Nodes pass carryUp to their higher neighbor and carryDown to their lower
 * neighbor. Scalar methods consume messages synchronously. Chunked methods use
 * coroutine workers and channels between adjacent chunks, bounded by the
 * requested worker count (logical processors by default).
 * Addition messages contain one bit; shifts can pass up to 63 bits, and fused
 * 3n+1 can pass 0, 1, or 2. Instances are not thread-safe.
 * BigInteger is used only for import/export and size/step measurements.
 */
class LinkedCollatzInteger private constructor() {
    private class Node(var word: Long) {
        var lower: Node? = null
        var higher: Node? = null
        var carryUp = 0UL
        var carryDown = 0UL

        fun sendUp(message: ULong) { higher?.carryUp = message }
        fun sendDown(message: ULong) { lower?.carryDown = message }
        fun takeUp(): ULong = carryUp.also { carryUp = 0UL }
        fun takeDown(): ULong = carryDown.also { carryDown = 0UL }
    }

    private var lowest = Node(0)
    private var highest = lowest
    private data class Chunk(val low: Node, val high: Node)
    private data class CarryMessage(val bits: ULong)
    private var cachedChunks: List<Chunk>? = null
    private var cachedWorkers = 0

    /** Most recent chunk count; fewer workers are used when there are fewer words. */
    var lastChunkCount: Int = 1
        private set

    constructor(value: Long = 0) : this(BigInteger.valueOf(value))

    constructor(value: BigInteger) : this() {
        require(value.signum() >= 0) { "LinkedCollatzInteger requires a nonnegative value." }
        val bytes = value.toByteArray()
        val count = (value.bitLength().toLong() + 7) / 8
        var node = lowest
        for (index in 0 until count.toInt()) {
            if (index != 0 && index % 8 == 0) node = appendHigh(0)
            node.word = node.word or
                ((bytes[bytes.lastIndex - index].toLong() and 255) shl ((index % 8) * 8))
        }
    }

    val isZero: Boolean get() = lowest === highest && lowest.word == 0L
    val isOdd: Boolean get() = lowest.word and 1L != 0L

    /** No fixed-width counter limits the size of the linked representation. */
    val bitLength: BigInteger
        get() {
            if (isZero) return BigInteger.ZERO
            var bits = BigInteger.valueOf((64 - java.lang.Long.numberOfLeadingZeros(highest.word)).toLong())
            var node = highest.lower
            while (node != null) {
                bits = bits.add(SIXTY_FOUR)
                node = node.lower
            }
            return bits
        }

    fun copy(): LinkedCollatzInteger = fromWords(words())

    /** Streams unsigned word bit patterns from lowest to highest. */
    fun words(): Sequence<Long> = sequence {
        var node: Node? = lowest
        while (node != null) {
            yield(node.word)
            node = node.higher
        }
    }

    fun isPowerOfTwo(): Boolean {
        if (java.lang.Long.bitCount(highest.word) != 1) return false
        var node = highest.lower
        while (node != null) {
            if (node.word != 0L) return false
            node = node.lower
        }
        return true
    }

    /** Adds in place, including self-addition, forwarding carries upward. */
    fun addInPlace(other: LinkedCollatzInteger): LinkedCollatzInteger {
        var current: Node? = lowest
        var operand: Node? = other.lowest
        while (current != null) {
            // Save before growing the list, especially when other === this.
            val otherNext = operand?.higher
            val a = current.word.toULong()
            val b = operand?.word?.toULong() ?: 0UL
            val partial = a + b
            val sum = partial + current.takeUp()
            val carry = if (partial < a || sum < partial) 1UL else 0UL
            current.word = sum.toLong()
            if (current.higher == null && (otherNext != null || carry != 0UL)) appendHigh(0)
            current.sendUp(carry)
            current = current.higher
            operand = otherNext
        }
        return this
    }

    fun shiftLeftInPlace(bitCount: Long): LinkedCollatzInteger {
        require(bitCount >= 0) { "Shift count must be nonnegative." }
        if (isZero || bitCount == 0L) return this
        val shift = (bitCount % 64).toInt()
        if (shift != 0) {
            var node: Node? = lowest
            while (node != null) {
                val original = node.word.toULong()
                node.word = ((original shl shift) or node.takeUp()).toLong()
                val carry = original shr (64 - shift)
                // Append only after processing the old highest word.
                val next = node.higher
                if (next == null && carry != 0UL) appendHigh(carry.toLong())
                else node.sendUp(carry)
                node = next
            }
        }
        var wholeWords = bitCount / 64
        while (wholeWords > 0) {
            val node = Node(0)
            node.higher = lowest
            lowest.lower = node
            lowest = node
            cachedChunks = null
            wholeWords--
        }
        return this
    }

    fun shiftRightInPlace(bitCount: Long): LinkedCollatzInteger {
        require(bitCount >= 0) { "Shift count must be nonnegative." }
        var wholeWords = bitCount / 64
        while (wholeWords > 0) {
            val next = lowest.higher
            if (next == null) {
                lowest.word = 0
                return this
            }
            lowest.higher = null
            next.lower = null
            lowest = next
            cachedChunks = null
            wholeWords--
        }
        shiftRightWithinWords((bitCount % 64).toInt())
        return this
    }

    private fun shiftRightWithinWords(shift: Int) {
        if (shift == 0) return
        var node: Node? = highest
        while (node != null) {
            val original = node.word.toULong()
            node.word = ((original shr shift) or node.takeDown()).toLong()
            node.sendDown(original shl (64 - shift))
            node = node.lower
        }
        normalize()
    }

    /** 3n+1 with a 0..2 carry message between nodes; no second integer needed. */
    fun threeTimesPlusOneInPlace(): LinkedCollatzInteger {
        lowest.carryUp = 1UL
        var node: Node? = lowest
        while (node != null) {
            val current = node.word.toULong()
            val twice = current + current
            val triple = twice + current
            val sum = triple + node.takeUp()
            val carry = (if (twice < current) 1UL else 0UL) +
                (if (triple < twice) 1UL else 0UL) + (if (sum < triple) 1UL else 0UL)
            node.word = sum.toLong()
            val next = node.higher
            if (next == null && carry != 0UL) appendHigh(carry.toLong())
            else node.sendUp(carry)
            node = next
        }
        return this
    }

    /** Zero returns 0 by convention. */
    fun trailingZeroBits(): BigInteger {
        if (isZero) return BigInteger.ZERO
        var node = lowest
        var bits = BigInteger.ZERO
        while (node.word == 0L) {
            bits = bits.add(SIXTY_FOUR)
            node = node.higher!!
        }
        return bits.add(BigInteger.valueOf(java.lang.Long.numberOfTrailingZeros(node.word).toLong()))
    }

    /** Returns the number of halving steps, without narrowing it to Int or Long. */
    fun acceleratedStepInPlace(): BigInteger {
        require(!isZero) { "Collatz steps require a positive value." }
        if (isOdd) threeTimesPlusOneInPlace()
        var cancelled = BigInteger.ZERO
        while (lowest.word == 0L) {
            val next = lowest.higher!!
            lowest.higher = null
            next.lower = null
            lowest = next
            cachedChunks = null
            cancelled = cancelled.add(SIXTY_FOUR)
        }
        val shift = java.lang.Long.numberOfTrailingZeros(lowest.word)
        shiftRightWithinWords(shift)
        return cancelled.add(BigInteger.valueOf(shift.toLong()))
    }

    /** Export has Java BigInteger's range limit; linked arithmetic does not. */
    fun toBigInteger(): BigInteger {
        val bits = bitLength
        if (bits > BigInteger.valueOf(Int.MAX_VALUE.toLong())) {
            throw ArithmeticException("Value exceeds Java BigInteger's supported bit range.")
        }
        val bytes = ByteArray(maxOf(1, ((bits.toLong() + 7) / 8).toInt()))
        var node = lowest
        for (index in bytes.indices) {
            if (index != 0 && index % 8 == 0) node = node.higher!!
            bytes[bytes.lastIndex - index] = (node.word ushr ((index % 8) * 8)).toByte()
        }
        return BigInteger(1, bytes)
    }

    override fun toString(): String = toBigInteger().toString()

    private fun appendHigh(word: Long): Node {
        cachedChunks = null
        val node = Node(word)
        node.lower = highest
        highest.higher = node
        highest = node
        return node
    }

    private fun normalize() {
        while (highest !== lowest && highest.word == 0L) {
            cachedChunks = null
            val previous = highest.lower!!
            highest.lower = null
            previous.higher = null
            highest = previous
        }
    }

    /**
     * Local multiplication runs in parallel. Each chunk then receives a carry
     * from below, corrects its low words, and sends its final carry upward.
     * Call from one owning coroutine; do not access the value until it returns.
     */
    suspend fun threeTimesPlusOneChunkedInPlace(
        workers: Int = Runtime.getRuntime().availableProcessors()
    ): LinkedCollatzInteger {
        val chunks = chunks(workers)
        if (chunks.size == 1) return threeTimesPlusOneInPlace()
        val highCarry = coroutineScope {
            val channels = List(chunks.size - 1) { Channel<CarryMessage>(1) }
            try {
                chunks.mapIndexed { index, chunk ->
                    async(Dispatchers.Default.limitedParallelism(workers)) {
                        var node = chunk.low
                        var carry = 0UL
                        var visited = 0
                        while (true) {
                            if (visited++ and 1023 == 0) ensureActive()
                            val current = node.word.toULong()
                            val twice = current + current
                            val triple = twice + current
                            val sum = triple + carry
                            carry = (if (twice < current) 1UL else 0UL) +
                                (if (triple < twice) 1UL else 0UL) +
                                (if (sum < triple) 1UL else 0UL)
                            node.word = sum.toLong()
                            if (node === chunk.high) break
                            node = node.higher!!
                        }
                        var correction = if (index == 0) 1UL else channels[index - 1].receive().bits
                        node = chunk.low
                        while (correction != 0UL) {
                            ensureActive()
                            val original = node.word.toULong()
                            val sum = original + correction
                            node.word = sum.toLong()
                            correction = if (sum < original) 1UL else 0UL
                            if (node === chunk.high) break
                            node = node.higher!!
                        }
                        val outgoing = carry + correction
                        if (index < channels.size) channels[index].send(CarryMessage(outgoing))
                        outgoing
                    }
                }.awaitAll().last()
            } finally {
                channels.forEach { it.cancel() }
            }
        }
        // Topology changes happen only after every worker has finished.
        if (highCarry != 0UL) appendHigh(highCarry.toLong())
        return this
    }

    suspend fun shiftLeftChunkedInPlace(
        bitCount: Long, workers: Int = Runtime.getRuntime().availableProcessors()
    ): LinkedCollatzInteger {
        require(bitCount >= 0) { "Shift count must be nonnegative." }
        require(workers > 0) { "Worker count must be positive." }
        if (isZero || bitCount == 0L) return this
        val shift = (bitCount % 64).toInt()
        if (shift != 0) shiftChunks(shift, true, workers)
        return shiftLeftInPlace(bitCount - shift)
    }

    suspend fun shiftRightChunkedInPlace(
        bitCount: Long, workers: Int = Runtime.getRuntime().availableProcessors()
    ): LinkedCollatzInteger {
        require(bitCount >= 0) { "Shift count must be nonnegative." }
        require(workers > 0) { "Worker count must be positive." }
        val shift = (bitCount % 64).toInt()
        shiftRightInPlace(bitCount - shift)
        if (shift != 0 && !isZero) shiftChunks(shift, false, workers)
        return this
    }

    /** Publishes original boundary bits before any worker overwrites its words. */
    private suspend fun shiftChunks(shift: Int, left: Boolean, workers: Int) {
        val chunks = chunks(workers)
        if (chunks.size == 1) {
            if (left) shiftLeftInPlace(shift.toLong()) else shiftRightWithinWords(shift)
            return
        }
        val highCarry = coroutineScope {
            val channels = List(chunks.size - 1) { Channel<CarryMessage>(1) }
            try {
                chunks.mapIndexed { index, chunk ->
                    async(Dispatchers.Default.limitedParallelism(workers)) {
                        var node = if (left) chunk.low else chunk.high
                        val outgoing = if (left) chunk.high.word.toULong() shr (64 - shift)
                            else chunk.low.word.toULong() shl (64 - shift)
                        // Buffered channels let all chunks publish before receiving.
                        if (left && index < channels.size) channels[index].send(CarryMessage(outgoing))
                        if (!left && index > 0) channels[index - 1].send(CarryMessage(outgoing))
                        var incoming = if (left) {
                            if (index == 0) 0UL else channels[index - 1].receive().bits
                        } else {
                            if (index == chunks.lastIndex) 0UL else channels[index].receive().bits
                        }
                        var visited = 0
                        while (true) {
                            if (visited++ and 1023 == 0) ensureActive()
                            val original = node.word.toULong()
                            node.word = ((if (left) original shl shift else original shr shift) or incoming).toLong()
                            incoming = if (left) original shr (64 - shift) else original shl (64 - shift)
                            if (node === (if (left) chunk.high else chunk.low)) break
                            node = (if (left) node.higher else node.lower)!!
                        }
                        outgoing
                    }
                }.awaitAll().last()
            } finally {
                channels.forEach { it.cancel() }
            }
        }
        if (left && highCarry != 0UL) appendHigh(highCarry.toLong())
        if (!left) normalize()
    }

    suspend fun acceleratedStepChunkedInPlace(
        workers: Int = Runtime.getRuntime().availableProcessors()
    ): BigInteger {
        require(workers > 0) { "Worker count must be positive." }
        require(!isZero) { "Collatz steps require a positive value." }
        if (isOdd) threeTimesPlusOneChunkedInPlace(workers)
        var cancelled = BigInteger.ZERO
        while (lowest.word == 0L) {
            val next = lowest.higher!!
            lowest.higher = null
            next.lower = null
            lowest = next
            cachedChunks = null
            cancelled = cancelled.add(SIXTY_FOUR)
        }
        val shift = java.lang.Long.numberOfTrailingZeros(lowest.word)
        if (shift != 0) shiftChunks(shift, false, workers)
        return cancelled.add(BigInteger.valueOf(shift.toLong()))
    }

    /** Only chunk descriptors are array-backed; the integer stays fully linked. */
    private fun chunks(workers: Int): List<Chunk> {
        require(workers > 0) { "Worker count must be positive." }
        cachedChunks?.let { if (cachedWorkers == workers) return it }
        var count = BigInteger.ZERO
        var node: Node? = lowest
        while (node != null) {
            count = count.add(BigInteger.ONE)
            node = node.higher
        }
        val chunkCount = count.min(BigInteger.valueOf(workers.toLong())).toInt()
        val (size, extra) = count.divideAndRemainder(BigInteger.valueOf(chunkCount.toLong()))
        val chunks = ArrayList<Chunk>(chunkCount)
        var low = lowest
        repeat(chunkCount) { index ->
            var remaining = size.subtract(BigInteger.ONE)
            if (index < extra.toInt()) remaining = remaining.add(BigInteger.ONE)
            var high = low
            // Long bounds a traversal batch, never the total representation.
            while (remaining.signum() > 0) {
                var batch = remaining.min(BigInteger.valueOf(Long.MAX_VALUE)).toLong()
                remaining = remaining.subtract(BigInteger.valueOf(batch))
                while (batch > 0) { high = high.higher!!; batch-- }
            }
            chunks.add(Chunk(low, high))
            if (index < chunkCount - 1) low = high.higher!!
        }
        lastChunkCount = chunkCount
        cachedWorkers = workers
        cachedChunks = chunks
        return chunks
    }

    companion object {
        private val SIXTY_FOUR = BigInteger.valueOf(64)

        /** Streaming construction bypasses BigInteger and array size limits. Empty means zero. */
        fun fromWords(words: Sequence<Long>): LinkedCollatzInteger {
            val result = LinkedCollatzInteger()
            val iterator = words.iterator()
            if (iterator.hasNext()) result.lowest.word = iterator.next()
            while (iterator.hasNext()) result.appendHigh(iterator.next())
            result.normalize()
            return result
        }
    }
}

fun main() = runBlocking {
    val value = LinkedCollatzInteger(randBigInteger())
    val workers = Runtime.getRuntime().availableProcessors()
    println("Starting chunked linked Collatz calculation with ${value.bitLength} bits, workers=$workers")
    var steps = 0L
    val started = System.nanoTime()
    do {
        value.acceleratedStepChunkedInPlace(workers)
        steps++
    } while (!value.isPowerOfTwo())
    val elapsedMillis = (System.nanoTime() - started) / 1_000_000
    println("Reached the power-of-two line: n=$value, steps=$steps, elapsed=${elapsedMillis}ms")
}
