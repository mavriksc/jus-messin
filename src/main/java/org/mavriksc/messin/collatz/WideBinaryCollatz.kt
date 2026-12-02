package org.mavriksc.messin.collatz

import java.io.File
import java.math.BigInteger
import java.util.SplittableRandom
import kotlin.math.max

/** Measurements from one exact accelerated odd Collatz step. */
data class WideCollatzStep(
    val cancelledBits: Int,
    val sourceBitLength: Int,
    val rawBitLength: Int,
    val destinationBitLength: Int
)

/**
 * Mutable arbitrary-width unsigned integer stored as little-endian 64-bit lanes.
 *
 * The packed layout permits lane-wise bit statistics and leaves room for JVM
 * Vector API kernels. The exact `3n + 1` update has a cross-lane carry chain,
 * so this implementation deliberately keeps that part scalar and allocation-free.
 */
class SimdBinaryCollatz private constructor(
    private var lanes: LongArray,
    private var usedLanes: Int
) {
    val bitLength: Int
        get() {
            if (usedLanes == 1 && lanes[0] == 0L) return 0
            return (usedLanes - 1) * Long.SIZE_BITS +
                (Long.SIZE_BITS - java.lang.Long.numberOfLeadingZeros(lanes[usedLanes - 1]))
        }

    val isZero: Boolean
        get() = usedLanes == 1 && lanes[0] == 0L

    val isOdd: Boolean
        get() = lanes[0] and 1L != 0L

    val isOne: Boolean
        get() = usedLanes == 1 && lanes[0] == 1L

    fun copy(): SimdBinaryCollatz = SimdBinaryCollatz(lanes.copyOf(), usedLanes)

    fun hammingWeight(): Long {
        var total = 0L
        for (index in 0 until usedLanes) total += java.lang.Long.bitCount(lanes[index])
        return total
    }

    fun trailingZeroBits(): Int {
        if (isZero) return 0
        var index = 0
        while (lanes[index] == 0L) index++
        return index * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(lanes[index])
    }

    fun trailingOneBits(): Int {
        var index = 0
        while (index < usedLanes && lanes[index] == -1L) index++
        return if (index == usedLanes) {
            usedLanes * Long.SIZE_BITS
        } else {
            index * Long.SIZE_BITS + java.lang.Long.numberOfTrailingZeros(lanes[index].inv())
        }
    }

    /** Applies `(3n + 1) / 2^v2(3n+1)` exactly, using `3n = n + (n << 1)`. */
    fun acceleratedOddStepInPlace(): WideCollatzStep {
        require(isOdd) { "Accelerated Collatz steps require a positive odd value." }
        val sourceBits = bitLength
        ensureCapacity(usedLanes + 1)

        var shiftedSourceBit = 0UL
        var additionCarry = 1UL
        for (index in 0 until usedLanes) {
            val source = lanes[index].toULong()
            val shiftedSource = (source shl 1) or shiftedSourceBit
            val partial = source + shiftedSource
            val partialOverflow = partial < source
            val sum = partial + additionCarry
            val carryOverflow = sum < partial
            lanes[index] = sum.toLong()
            additionCarry = if (partialOverflow || carryOverflow) 1UL else 0UL
            shiftedSourceBit = source shr 63
        }

        val newHighLane = shiftedSourceBit + additionCarry
        if (newHighLane != 0UL) lanes[usedLanes++] = newHighLane.toLong()
        val rawBits = bitLength
        val cancelled = trailingZeroBits()
        shiftRightInPlace(cancelled)
        return WideCollatzStep(cancelled, sourceBits, rawBits, bitLength)
    }

    /**
     * Advances any positive binary value to the next odd Collatz value.
     * Even inputs only shed their existing power of two; odd inputs use the
     * exact shift/self-add/+1 operation above.
     */
    fun acceleratedStepInPlace(): WideCollatzStep {
        require(!isZero) { "Collatz steps require a positive value." }
        if (isOdd) return acceleratedOddStepInPlace()
        val sourceBits = bitLength
        val cancelled = trailingZeroBits()
        shiftRightInPlace(cancelled)
        return WideCollatzStep(cancelled, sourceBits, sourceBits, bitLength)
    }

    fun toBinaryString(): String {
        if (isZero) return "0"
        return buildString(bitLength) {
            append(java.lang.Long.toUnsignedString(lanes[usedLanes - 1], 2))
            for (index in usedLanes - 2 downTo 0) {
                append(java.lang.Long.toUnsignedString(lanes[index], 2).padStart(64, '0'))
            }
        }
    }

    override fun toString(): String = toBinaryString()

    fun toULongExact(): ULong {
        require(usedLanes == 1) { "Value does not fit in an unsigned 64-bit integer." }
        return lanes[0].toULong()
    }

    /** Stable, inexpensive identity for recording large experimental states. */
    fun fingerprint(): String {
        var hash = 0xCBF29CE484222325UL
        for (index in 0 until usedLanes) {
            hash = (hash xor lanes[index].toULong()) * 0x100000001B3UL
        }
        hash = (hash xor usedLanes.toULong()) * 0x100000001B3UL
        return hash.toString(16).uppercase().padStart(16, '0')
    }

    private fun shiftRightInPlace(bitCount: Int) {
        require(bitCount >= 0)
        if (bitCount == 0) return
        val wordShift = bitCount / Long.SIZE_BITS
        val intraWordShift = bitCount % Long.SIZE_BITS
        val destinationLanes = usedLanes - wordShift
        for (destination in 0 until destinationLanes) {
            val source = destination + wordShift
            var value = lanes[source].toULong() shr intraWordShift
            if (intraWordShift != 0 && source + 1 < usedLanes) {
                value = value or (lanes[source + 1].toULong() shl (Long.SIZE_BITS - intraWordShift))
            }
            lanes[destination] = value.toLong()
        }
        usedLanes = max(1, destinationLanes)
        normalize()
    }

    private fun normalize() {
        while (usedLanes > 1 && lanes[usedLanes - 1] == 0L) usedLanes--
    }

    private fun ensureCapacity(required: Int) {
        if (required <= lanes.size) return
        lanes = lanes.copyOf(max(required, lanes.size * 2))
    }

    companion object {
        fun fromBinaryString(binary: String): SimdBinaryCollatz {
            require(binary.isNotEmpty()) { "A binary string cannot be empty." }
            require(binary.all { it == '0' || it == '1' }) { "Binary strings may contain only 0 and 1." }
            val normalized = binary.trimStart('0').ifEmpty { "0" }
            val laneCount = (normalized.length + 63) / 64
            val lanes = LongArray(laneCount)
            var destination = 0
            var end = normalized.length
            while (end > 0) {
                val start = max(0, end - 64)
                lanes[destination++] = normalized.substring(start, end).toULong(2).toLong()
                end = start
            }
            return SimdBinaryCollatz(lanes, laneCount)
        }

        fun deterministicRandom(bitLength: Int, seed: Long): SimdBinaryCollatz {
            require(bitLength > 0) { "Bit length must be positive." }
            val laneCount = (bitLength + 63) / 64
            val random = SplittableRandom(seed)
            val lanes = LongArray(laneCount) { random.nextLong() }
            val highBits = bitLength % 64
            if (highBits != 0) lanes[laneCount - 1] = lanes[laneCount - 1] and (-1L ushr (64 - highBits))
            lanes[laneCount - 1] = lanes[laneCount - 1] or (1L shl ((bitLength - 1) % 64))
            lanes[0] = lanes[0] or 1L
            return SimdBinaryCollatz(lanes, laneCount)
        }
    }
}

data class WideCollatzSample(
    val step: Int,
    val bitLength: Int,
    val bitLengthDelta: Int,
    val maximumBitLength: Int,
    val meanCancellation: Double,
    val hammingWeight: Long,
    val fingerprint: String
)

data class WideLaunchException(
    val startStep: Int,
    val sourceBitLength: Int,
    val stepsToContractingPrefix: Int,
    val totalCancelledBits: Int,
    val maximumCancellationDebt: Int,
    val cancellationWord: List<Int>
)

data class WideLaunchProfile(
    val resolvedStarts: Int,
    val unresolvedTailStarts: Int,
    val delayHistogram: Map<Int, Long>,
    val maximumDelay: Int,
    val maximumDebt: Int,
    val longestExceptions: List<WideLaunchException>
)

data class CancellationResidueLiftProfile(
    val totalLiftCount: Int,
    val zeroLiftCount: Int,
    val longestZeroLiftRun: Int,
    val terminalZeroLiftRun: Int,
    val sourceResidue: BigInteger,
    val sourceModulus: BigInteger,
    val sourceSuffixBinary: String
)

/**
 * Tracks the newly selected high-bit chunk as an exact cancellation word is
 * extended. A zero lift means the longer residue is numerically unchanged.
 */
fun cancellationResidueLiftProfile(word: List<Int>): CancellationResidueLiftProfile {
    require(word.isNotEmpty())
    var previousResidue = BigInteger.ONE
    var previousModulus = BigInteger.TWO
    var currentZeroRun = 0
    var longestZeroRun = 0
    var zeroCount = 0
    var finalClass: CancellationWordClass? = null
    for (length in 1..word.size) {
        val currentClass = cancellationWordClass(word.take(length))
        val difference = currentClass.sourceResidue.subtract(previousResidue)
        check(difference.signum() >= 0 && difference.mod(previousModulus) == BigInteger.ZERO)
        val liftChunk = difference.divide(previousModulus)
        if (liftChunk == BigInteger.ZERO) {
            zeroCount++
            currentZeroRun++
            longestZeroRun = max(longestZeroRun, currentZeroRun)
        } else {
            currentZeroRun = 0
        }
        previousResidue = currentClass.sourceResidue
        previousModulus = currentClass.modulus
        finalClass = currentClass
    }
    val result = checkNotNull(finalClass)
    return CancellationResidueLiftProfile(
        totalLiftCount = word.size,
        zeroLiftCount = zeroCount,
        longestZeroLiftRun = longestZeroRun,
        terminalZeroLiftRun = currentZeroRun,
        sourceResidue = result.sourceResidue,
        sourceModulus = result.modulus,
        sourceSuffixBinary = result.sourceSuffixBinary
    )
}

/**
 * Exact dyadic-mass sum for cancellation words whose m-step multiplier has
 * not contracted: `sum choose(K-1,m-1)/2^K` for `m <= K <= log2(3^m)`.
 */
fun endpointNoncontractingWordProbability(stepCount: Int): Double {
    require(stepCount > 0)
    val maximumShifts = BigInteger.valueOf(3).pow(stepCount).bitLength() - 1
    var combinations = BigInteger.ONE // choose(stepCount - 1, stepCount - 1)
    var probability = 0.0
    for (totalShifts in stepCount..maximumShifts) {
        if (totalShifts > stepCount) {
            combinations = combinations
                .multiply(BigInteger.valueOf((totalShifts - 1).toLong()))
                .divide(BigInteger.valueOf((totalShifts - stepCount).toLong()))
        }
        probability += Math.scalb(combinations.toDouble(), -totalShifts)
    }
    return probability
}

/**
 * Dyadic mass of positive cancellation words that remain noncontracting at
 * every prefix. Entry m-1 is the exact finite sum after m odd steps.
 */
fun noncontractingPrefixSurvivalProbabilities(maximumSteps: Int): List<Double> {
    require(maximumSteps >= 0)
    if (maximumSteps == 0) return emptyList()
    var counts = arrayOf(BigInteger.ONE) // empty word at total shift zero
    var threePower = BigInteger.ONE
    return buildList(maximumSteps) {
        for (stepCount in 1..maximumSteps) {
            threePower = threePower.multiply(BigInteger.valueOf(3))
            val contractionThreshold = threePower.bitLength()
            val next = Array(contractionThreshold) { BigInteger.ZERO }
            var prefixCount = BigInteger.ZERO
            for (totalShifts in 1 until contractionThreshold) {
                if (totalShifts - 1 < counts.size) {
                    prefixCount = prefixCount.add(counts[totalShifts - 1])
                }
                next[totalShifts] = prefixCount
            }
            var probability = 0.0
            for (totalShifts in 1 until contractionThreshold) {
                probability += Math.scalb(next[totalShifts].toDouble(), -totalShifts)
            }
            add(probability)
            counts = next
        }
    }
}

data class WideCollatzExperiment(
    val requestedBitLength: Int,
    val steps: Int,
    val seed: Long,
    val initialBitLength: Int,
    val finalBitLength: Int,
    val minimumBitLength: Int,
    val maximumBitLength: Int,
    val firstStepBelowInitial: Int?,
    val totalCancelledBits: Long,
    val maximumCancellation: Int,
    val longestSingleCancellationRun: Int,
    val cancellationHistogram: Map<Int, Long>,
    val launchProfile: WideLaunchProfile,
    val elapsedMillis: Long,
    val samples: List<WideCollatzSample>
)

data class LaunchWidthRecord(
    val bitWidth: Int,
    val oddSeedsInspected: Long,
    val longestContractionDelay: Int,
    val longestDelaySeed: ULong,
    val maximumCancellationDebt: Int,
    val maximumDebtSeed: ULong,
    val maximumOddPeak: ULong,
    val maximumOddPeakSeed: ULong
)

data class BitLiftInductionCoverage(
    val liftedBitWidth: Int,
    val newOddSeeds: Long,
    val inheritedCertificates: Long,
    val boundaryCases: Long,
    val terminalBaseCases: Long,
    val inheritedFraction: Double,
    val maximumBoundaryBaseDelay: Int,
    val maximumBoundaryBaseSeed: ULong,
    val maximumBoundaryBaseTotalShifts: Int,
    val boundaryResolvedAtSplit: Long,
    val boundaryResolvedWithinFourSteps: Long,
    val boundarySplitContracting: Long,
    val contractingSplitExceptions: Long,
    val maximumSplitCancellationDebt: Int,
    val meanBoundaryRepairDepth: Double,
    val maximumBoundaryRepairDepth: Int,
    val maximumBoundaryRepairSeed: ULong
)

data class BitLiftBoundaryRepairClass(
    val liftedBitWidth: Int,
    val baseBoundaryCancellation: Int,
    val liftedBoundaryCancellation: Int,
    val count: Long,
    val resolvedAtSplit: Long,
    val resolvedWithinFourSteps: Long,
    val splitContracting: Long,
    val contractingSplitExceptions: Long,
    val maximumSplitCancellationDebt: Int,
    val meanRepairDepth: Double,
    val maximumRepairDepth: Int,
    val maximumRepairSeed: ULong
)

data class BitLiftInductionAudit(
    val coverage: List<BitLiftInductionCoverage>,
    val repairClasses: List<BitLiftBoundaryRepairClass>
)

private data class ULongLaunchSummary(
    val oddSteps: Int,
    val totalShifts: Int,
    val destination: ULong
)

private fun summarizeULongLaunch(seed: ULong, maximumOddSteps: Int): ULongLaunchSummary {
    require(seed > 1UL && seed and 1UL == 1UL)
    var current = seed
    var steps = 0
    var shifts = 0
    do {
        val step = acceleratedOddStep(current)
        current = step.destinationOdd
        steps++
        shifts += step.trailingZeros
        check(steps <= maximumOddSteps) { "Seed $seed exceeded the lift-induction step limit." }
    } while (current >= seed)
    return ULongLaunchSummary(steps, shifts, current)
}

private data class ULongBoundarySplit(
    val commonSteps: Int,
    val commonShifts: Int,
    val baseCancellation: Int,
    val liftedCancellation: Int
)

private fun traceULongBoundarySplit(
    base: ULong,
    lifted: ULong,
    maximumOddSteps: Int
): ULongBoundarySplit {
    var baseValue = base
    var liftedValue = lifted
    var commonSteps = 0
    var commonShifts = 0
    while (commonSteps < maximumOddSteps) {
        val baseStep = acceleratedOddStep(baseValue)
        val liftedStep = acceleratedOddStep(liftedValue)
        if (baseStep.trailingZeros != liftedStep.trailingZeros) {
            val difference = liftedValue - baseValue
            val boundaryDistance = difference.countTrailingZeroBits()
            val oddDifference = difference shr boundaryDistance
            val baseCancellation = baseStep.trailingZeros
            val liftedCancellation = liftedStep.trailingZeros
            check(baseCancellation >= boundaryDistance)
            if (baseCancellation > boundaryDistance) {
                check(liftedCancellation == boundaryDistance)
                val expected = (baseStep.destinationOdd shl (baseCancellation - boundaryDistance)) +
                    3UL * oddDifference
                check(liftedStep.destinationOdd == expected)
            } else {
                check(liftedCancellation > boundaryDistance)
                val expected = (baseStep.destinationOdd + 3UL * oddDifference) shr
                    (liftedCancellation - boundaryDistance)
                check(liftedStep.destinationOdd == expected)
            }
            return ULongBoundarySplit(
                commonSteps,
                commonShifts,
                baseCancellation,
                liftedCancellation
            )
        }
        commonSteps++
        commonShifts += baseStep.trailingZeros
        baseValue = baseStep.destinationOdd
        liftedValue = liftedStep.destinationOdd
    }
    error("Base $base and lift $lifted did not split within $maximumOddSteps steps.")
}

private data class MutableRepairClass(
    var count: Long = 0,
    var resolvedAtSplit: Long = 0,
    var resolvedWithinFourSteps: Long = 0,
    var splitContracting: Long = 0,
    var contractingSplitExceptions: Long = 0,
    var maximumSplitCancellationDebt: Int = 0,
    var totalRepairDepth: Long = 0,
    var maximumRepairDepth: Int = 0,
    var maximumRepairSeed: ULong = 0UL
)

/**
 * Audits the induction rule `base -> base + 2^B`. A lower seed's descending
 * word is inherited exactly when its source modulus `2^(K+1)` fits below the
 * newly introduced bit B.
 */
fun scanBitLiftInductionAudit(
    maximumBitWidth: Int = 24,
    maximumOddSteps: Int = 100_000
): BitLiftInductionAudit {
    require(maximumBitWidth in 2..31)
    val repairClasses = sortedMapOf<Triple<Int, Int, Int>, MutableRepairClass>(
        compareBy<Triple<Int, Int, Int>> { it.first }.thenBy { it.second }.thenBy { it.third }
    )
    val requiredShifts = mutableListOf(0)
    var threePower = BigInteger.ONE
    fun requiredForContraction(stepCount: Int): Int {
        while (requiredShifts.size <= stepCount) {
            threePower = threePower.multiply(BigInteger.valueOf(3))
            requiredShifts += threePower.bitLength()
        }
        return requiredShifts[stepCount]
    }
    val coverage = (2..maximumBitWidth).map { liftedWidth ->
        val boundaryBit = liftedWidth - 1
        val lastBase = (1UL shl boundaryBit) - 1UL
        var inherited = 0L
        var boundaryCases = 0L
        var terminalCases = 0L
        var maximumBoundaryDelay = 0
        var maximumBoundarySeed = 1UL
        var maximumBoundaryShifts = 0
        var resolvedAtSplit = 0L
        var resolvedWithinFour = 0L
        var splitContracting = 0L
        var contractingSplitExceptions = 0L
        var maximumSplitDebt = 0
        var totalRepairDepth = 0L
        var maximumRepairDepth = 0
        var maximumRepairSeed = 1UL
        var base = 1UL
        while (true) {
            if (base == 1UL) {
                terminalCases++
            } else {
                val launch = summarizeULongLaunch(base, maximumOddSteps)
                if (launch.totalShifts + 1 <= boundaryBit) {
                    inherited++
                } else {
                    boundaryCases++
                    if (launch.oddSteps > maximumBoundaryDelay) {
                        maximumBoundaryDelay = launch.oddSteps
                        maximumBoundarySeed = base
                        maximumBoundaryShifts = launch.totalShifts
                    }
                    val lifted = base + (1UL shl boundaryBit)
                    val split = traceULongBoundarySplit(base, lifted, maximumOddSteps)
                    check(split.commonShifts < boundaryBit)
                    check(split.commonShifts + split.baseCancellation >= boundaryBit)
                    val liftedLaunch = summarizeULongLaunch(lifted, maximumOddSteps)
                    val repairDepth = liftedLaunch.oddSteps - split.commonSteps
                    check(repairDepth > 0)
                    val splitDebt = max(
                        0,
                        requiredForContraction(split.commonSteps + 1) -
                            (split.commonShifts + split.liftedCancellation)
                    )
                    val contractingAtSplit = splitDebt == 0
                    check(repairDepth != 1 || contractingAtSplit)
                    if (repairDepth == 1) resolvedAtSplit++
                    if (repairDepth <= 4) resolvedWithinFour++
                    if (contractingAtSplit) splitContracting++
                    if (contractingAtSplit && repairDepth > 1) contractingSplitExceptions++
                    maximumSplitDebt = max(maximumSplitDebt, splitDebt)
                    totalRepairDepth += repairDepth
                    if (repairDepth > maximumRepairDepth) {
                        maximumRepairDepth = repairDepth
                        maximumRepairSeed = lifted
                    }
                    val repairClass = repairClasses.getOrPut(
                        Triple(liftedWidth, split.baseCancellation, split.liftedCancellation)
                    ) { MutableRepairClass() }
                    repairClass.count++
                    if (repairDepth == 1) repairClass.resolvedAtSplit++
                    if (repairDepth <= 4) repairClass.resolvedWithinFourSteps++
                    if (contractingAtSplit) repairClass.splitContracting++
                    if (contractingAtSplit && repairDepth > 1) repairClass.contractingSplitExceptions++
                    repairClass.maximumSplitCancellationDebt =
                        max(repairClass.maximumSplitCancellationDebt, splitDebt)
                    repairClass.totalRepairDepth += repairDepth
                    if (repairDepth > repairClass.maximumRepairDepth) {
                        repairClass.maximumRepairDepth = repairDepth
                        repairClass.maximumRepairSeed = lifted
                    }
                }
            }
            if (base == lastBase) break
            base += 2UL
        }
        val total = 1L shl (liftedWidth - 2)
        check(inherited + boundaryCases + terminalCases == total)
        BitLiftInductionCoverage(
            liftedWidth,
            total,
            inherited,
            boundaryCases,
            terminalCases,
            inherited.toDouble() / total,
            maximumBoundaryDelay,
            maximumBoundarySeed,
            maximumBoundaryShifts,
            resolvedAtSplit,
            resolvedWithinFour,
            splitContracting,
            contractingSplitExceptions,
            maximumSplitDebt,
            if (boundaryCases == 0L) 0.0 else totalRepairDepth.toDouble() / boundaryCases,
            maximumRepairDepth,
            maximumRepairSeed
        )
    }
    return BitLiftInductionAudit(
        coverage,
        repairClasses.map { (key, value) ->
            BitLiftBoundaryRepairClass(
                key.first,
                key.second,
                key.third,
                value.count,
                value.resolvedAtSplit,
                value.resolvedWithinFourSteps,
                value.splitContracting,
                value.contractingSplitExceptions,
                value.maximumSplitCancellationDebt,
                value.totalRepairDepth.toDouble() / value.count,
                value.maximumRepairDepth,
                value.maximumRepairSeed
            )
        }
    )
}

fun scanBitLiftInductionCoverage(
    maximumBitWidth: Int = 24,
    maximumOddSteps: Int = 100_000
): List<BitLiftInductionCoverage> =
    scanBitLiftInductionAudit(maximumBitWidth, maximumOddSteps).coverage

data class RepeatedNibbleLaunchRecord(
    val repeatedNibble: Int,
    val repeatCount: Int,
    val suffixHex: String,
    val seed: BigInteger,
    val seedHex: String,
    val bitWidth: Int,
    val oddStepsToLower: Int,
    val totalCancelledBits: Int,
    val maximumCancellationDebt: Int,
    val lowerOddValue: BigInteger,
    val maximumOddPeak: BigInteger,
    val terminalZeroResidueLiftRun: Int
)

data class RepeatedPatternBoundarySplit(
    val repeatedNibble: Int,
    val suffixHex: String,
    val baseRepeatCount: Int,
    val liftedRepeatCount: Int,
    val baseSeedHex: String,
    val liftedSeedHex: String,
    val firstChangedBit: Int,
    val guaranteedCommonSteps: Int,
    val guaranteedCommonShifts: Int,
    val actualCommonSteps: Int,
    val actualCommonShifts: Int,
    val extraCommonSteps: Int,
    val differenceValuationAfterCommonPrefix: Int,
    val predictedDifferenceValuation: Int,
    val baseNextCancellation: Int?,
    val liftedNextCancellation: Int?,
    val baseDelay: Int,
    val liftedDelay: Int,
    val delayChange: Int,
    val status: String
)

data class RepeatedPatternResonance(
    val repeatedNibble: Int,
    val suffixHex: String,
    val repeatCount: Int,
    val seedHex: String,
    val previousDelay: Int,
    val resonanceDelay: Int,
    val nextDelay: Int,
    val rise: Int,
    val fall: Int,
    val prominence: Int
)

private data class ExactBigLaunch(
    val word: List<Int>,
    val totalShifts: Int,
    val maximumDebt: Int,
    val lowerOddValue: BigInteger,
    val maximumOddPeak: BigInteger
)

private fun analyzeBigIntegerLaunch(seed: BigInteger, maximumOddSteps: Int): ExactBigLaunch {
    require(seed.signum() > 0 && seed.testBit(0))
    var current = seed
    var totalShifts = 0
    var maximumDebt = 0
    var maximumPeak = seed
    var threePower = BigInteger.ONE
    val word = mutableListOf<Int>()
    do {
        val raw = current.multiply(BigInteger.valueOf(3)).add(BigInteger.ONE)
        val cancellation = raw.lowestSetBit
        current = raw.shiftRight(cancellation)
        check(word.size + 1 <= maximumOddSteps) { "Seed $seed exceeded the launch scan step limit." }
        word += cancellation
        totalShifts += cancellation
        threePower = threePower.multiply(BigInteger.valueOf(3))
        maximumDebt = max(maximumDebt, max(0, threePower.bitLength() - totalShifts))
        maximumPeak = maximumPeak.max(current)
    } while (current >= seed)
    return ExactBigLaunch(word, totalShifts, maximumDebt, current, maximumPeak)
}

private fun nextBigIntegerOdd(value: BigInteger): Pair<Int, BigInteger> {
    val raw = value.multiply(BigInteger.valueOf(3)).add(BigInteger.ONE)
    val cancellation = raw.lowestSetBit
    return cancellation to raw.shiftRight(cancellation)
}

fun analyzeRepeatedPatternBoundarySplit(
    base: RepeatedNibbleLaunchRecord,
    lifted: RepeatedNibbleLaunchRecord,
    maximumCommonSteps: Int = 100_000
): RepeatedPatternBoundarySplit {
    require(base.repeatedNibble == lifted.repeatedNibble)
    require(base.suffixHex == lifted.suffixHex)
    require(lifted.repeatCount == base.repeatCount + 1)
    require(lifted.seed > base.seed)
    val difference = lifted.seed.subtract(base.seed)
    val firstChangedBit = difference.lowestSetBit

    var guaranteedValue = base.seed
    var guaranteedSteps = 0
    var guaranteedShifts = 0
    while (guaranteedSteps < maximumCommonSteps) {
        val (cancellation, destination) = nextBigIntegerOdd(guaranteedValue)
        if (guaranteedShifts + cancellation + 1 > firstChangedBit) break
        guaranteedSteps++
        guaranteedShifts += cancellation
        guaranteedValue = destination
    }

    var baseValue = base.seed
    var liftedValue = lifted.seed
    var commonSteps = 0
    var commonShifts = 0
    var baseNext: Int? = null
    var liftedNext: Int? = null
    var status = "STEP_LIMIT"
    while (commonSteps < maximumCommonSteps) {
        if (baseValue == liftedValue) {
            status = "COALESCED"
            break
        }
        val baseStep = nextBigIntegerOdd(baseValue)
        val liftedStep = nextBigIntegerOdd(liftedValue)
        if (baseStep.first != liftedStep.first) {
            baseNext = baseStep.first
            liftedNext = liftedStep.first
            status = "SPLIT"
            break
        }
        commonSteps++
        commonShifts += baseStep.first
        baseValue = baseStep.second
        liftedValue = liftedStep.second
    }
    val differenceAfterPrefix = liftedValue.subtract(baseValue).abs()
    val actualValuation = if (differenceAfterPrefix.signum() == 0) -1 else differenceAfterPrefix.lowestSetBit
    return RepeatedPatternBoundarySplit(
        base.repeatedNibble,
        base.suffixHex,
        base.repeatCount,
        lifted.repeatCount,
        base.seedHex,
        lifted.seedHex,
        firstChangedBit,
        guaranteedSteps,
        guaranteedShifts,
        commonSteps,
        commonShifts,
        commonSteps - guaranteedSteps,
        actualValuation,
        firstChangedBit - commonShifts,
        baseNext,
        liftedNext,
        base.oddStepsToLower,
        lifted.oddStepsToLower,
        lifted.oddStepsToLower - base.oddStepsToLower,
        status
    )
}

fun analyzeRepeatedPatternBoundarySplits(
    records: List<RepeatedNibbleLaunchRecord>
): List<RepeatedPatternBoundarySplit> = records
    .groupBy { it.repeatedNibble to it.suffixHex }
    .values
    .flatMap { family ->
        family.sortedBy { it.repeatCount }.zipWithNext(::analyzeRepeatedPatternBoundarySplit)
    }
    .sortedWith(
        compareBy<RepeatedPatternBoundarySplit> { it.repeatedNibble }
            .thenBy { it.suffixHex }
            .thenBy { it.baseRepeatCount }
    )

fun findRepeatedPatternResonances(
    records: List<RepeatedNibbleLaunchRecord>
): List<RepeatedPatternResonance> = records
    .groupBy { it.repeatedNibble to it.suffixHex }
    .values
    .flatMap { family ->
        val sorted = family.sortedBy { it.repeatCount }
        (1 until sorted.lastIndex).mapNotNull { index ->
            val previous = sorted[index - 1]
            val current = sorted[index]
            val next = sorted[index + 1]
            if (current.oddStepsToLower <= previous.oddStepsToLower ||
                current.oddStepsToLower <= next.oddStepsToLower
            ) {
                null
            } else {
                val rise = current.oddStepsToLower - previous.oddStepsToLower
                val fall = current.oddStepsToLower - next.oddStepsToLower
                RepeatedPatternResonance(
                    current.repeatedNibble,
                    current.suffixHex,
                    current.repeatCount,
                    current.seedHex,
                    previous.oddStepsToLower,
                    current.oddStepsToLower,
                    next.oddStepsToLower,
                    rise,
                    fall,
                    minOf(rise, fall)
                )
            }
        }
    }
    .sortedWith(
        compareByDescending<RepeatedPatternResonance> { it.prominence }
            .thenByDescending { it.resonanceDelay }
            .thenBy { it.seedHex }
    )

fun scanRepeatedNibbleLaunchFamily(
    repeatedNibble: Int,
    suffixHex: String,
    maximumRepeatCount: Int = 12,
    maximumOddSteps: Int = 100_000
): List<RepeatedNibbleLaunchRecord> {
    require(repeatedNibble in 0..15)
    require(maximumRepeatCount > 0)
    require(suffixHex.isNotEmpty() && suffixHex.all { it.digitToIntOrNull(16) != null })
    val suffix = suffixHex.uppercase()
    return (1..maximumRepeatCount).map { repeatCount ->
        val seedHex = repeatedNibble.toString(16).uppercase().repeat(repeatCount) + suffix
        val seed = seedHex.toBigInteger(16)
        require(seed.testBit(0)) { "The structured launch seed must be odd." }
        val launch = analyzeBigIntegerLaunch(seed, maximumOddSteps)
        val lifts = cancellationResidueLiftProfile(launch.word)
        RepeatedNibbleLaunchRecord(
            repeatedNibble,
            repeatCount,
            suffix,
            seed,
            seedHex,
            seed.bitLength(),
            launch.word.size,
            launch.totalShifts,
            launch.maximumDebt,
            launch.lowerOddValue,
            launch.maximumOddPeak,
            lifts.terminalZeroLiftRun
        )
    }
}

fun scanRepeatedNibbleSuffixGrid(
    maximumRepeatCount: Int = 6,
    maximumOddSteps: Int = 100_000
): List<RepeatedNibbleLaunchRecord> = buildList {
    for (nibble in 1..15) {
        for (suffixValue in 1..255 step 2) {
            val suffix = suffixValue.toString(16).uppercase().padStart(2, '0')
            for (repeatCount in 1..maximumRepeatCount) {
                val seedHex = nibble.toString(16).uppercase().repeat(repeatCount) + suffix
                val seed = seedHex.toBigInteger(16)
                val launch = analyzeBigIntegerLaunch(seed, maximumOddSteps)
                add(
                    RepeatedNibbleLaunchRecord(
                        nibble,
                        repeatCount,
                        suffix,
                        seed,
                        seedHex,
                        seed.bitLength(),
                        launch.word.size,
                        launch.totalShifts,
                        launch.maximumDebt,
                        launch.lowerOddValue,
                        launch.maximumOddPeak,
                        -1
                    )
                )
            }
        }
    }
}.sortedWith(
    compareByDescending<RepeatedNibbleLaunchRecord> { it.oddStepsToLower }
        .thenByDescending { it.maximumCancellationDebt }
        .thenBy { it.seed }
)

fun scanLaunchWidthRecords(
    minimumWidth: Int = 2,
    maximumWidth: Int = 20,
    maximumOddSteps: Int = 100_000
): List<LaunchWidthRecord> {
    require(minimumWidth in 2..maximumWidth)
    require(maximumWidth <= 31) { "The bounded ULong launch scan is limited to 31-bit seeds." }
    val requiredShifts = mutableListOf(0)
    var threePower = BigInteger.ONE
    fun required(stepCount: Int): Int {
        while (requiredShifts.size <= stepCount) {
            threePower = threePower.multiply(BigInteger.valueOf(3))
            requiredShifts += threePower.bitLength()
        }
        return requiredShifts[stepCount]
    }

    return (minimumWidth..maximumWidth).map { width ->
        val first = (1UL shl (width - 1)) or 1UL
        val last = (1UL shl width) - 1UL
        var longestDelay = 0
        var longestSeed = first
        var maximumDebt = 0
        var debtSeed = first
        var maximumPeak = first
        var peakSeed = first
        var inspected = 0L
        var seed = first
        while (true) {
            var current = seed
            var steps = 0
            var totalShifts = 0
            var localDebt = 0
            var localPeak = seed
            do {
                val step = acceleratedOddStep(current)
                current = step.destinationOdd
                steps++
                check(steps <= maximumOddSteps) { "Seed $seed exceeded the launch scan step limit." }
                totalShifts += step.trailingZeros
                localDebt = max(localDebt, max(0, required(steps) - totalShifts))
                localPeak = maxOf(localPeak, current)
            } while (current >= seed)
            if (steps > longestDelay) {
                longestDelay = steps
                longestSeed = seed
            }
            if (localDebt > maximumDebt) {
                maximumDebt = localDebt
                debtSeed = seed
            }
            if (localPeak > maximumPeak) {
                maximumPeak = localPeak
                peakSeed = seed
            }
            inspected++
            if (seed == last) break
            seed += 2UL
        }
        LaunchWidthRecord(
            width,
            inspected,
            longestDelay,
            longestSeed,
            maximumDebt,
            debtSeed,
            maximumPeak,
            peakSeed
        )
    }
}

fun writeLaunchWidthRecords(records: List<LaunchWidthRecord>, outputDirectory: File) {
    outputDirectory.mkdirs()
    File(outputDirectory, "launch-width-records.csv").bufferedWriter().use { writer ->
        writer.appendLine("bitWidth,oddSeedsInspected,longestContractionDelay,longestDelaySeed,maximumCancellationDebt,maximumDebtSeed,maximumOddPeak,maximumOddPeakSeed")
        records.forEach { record ->
            writer.appendLine(
                "${record.bitWidth},${record.oddSeedsInspected},${record.longestContractionDelay}," +
                    "${record.longestDelaySeed},${record.maximumCancellationDebt},${record.maximumDebtSeed}," +
                    "${record.maximumOddPeak},${record.maximumOddPeakSeed}"
            )
        }
    }
}

fun writeBitLiftInductionCoverage(records: List<BitLiftInductionCoverage>, outputDirectory: File) {
    outputDirectory.mkdirs()
    File(outputDirectory, "bit-lift-induction-coverage.csv").bufferedWriter().use { writer ->
        writer.appendLine("liftedBitWidth,newOddSeeds,inheritedCertificates,boundaryCases,terminalBaseCases,inheritedFraction,maximumBoundaryBaseDelay,maximumBoundaryBaseSeed,maximumBoundaryBaseTotalShifts,boundaryResolvedAtSplit,boundaryResolvedWithinFourSteps,boundarySplitContracting,contractingSplitExceptions,maximumSplitCancellationDebt,meanBoundaryRepairDepth,maximumBoundaryRepairDepth,maximumBoundaryRepairSeed")
        records.forEach { record ->
            writer.appendLine(
                "${record.liftedBitWidth},${record.newOddSeeds},${record.inheritedCertificates}," +
                    "${record.boundaryCases},${record.terminalBaseCases},${record.inheritedFraction}," +
                    "${record.maximumBoundaryBaseDelay},${record.maximumBoundaryBaseSeed}," +
                    "${record.maximumBoundaryBaseTotalShifts},${record.boundaryResolvedAtSplit}," +
                    "${record.boundaryResolvedWithinFourSteps},${record.boundarySplitContracting}," +
                    "${record.contractingSplitExceptions},${record.maximumSplitCancellationDebt}," +
                    "${record.meanBoundaryRepairDepth}," +
                    "${record.maximumBoundaryRepairDepth},${record.maximumBoundaryRepairSeed}"
            )
        }
    }
}

fun writeBitLiftBoundaryRepairClasses(
    records: List<BitLiftBoundaryRepairClass>,
    outputDirectory: File
) {
    outputDirectory.mkdirs()
    File(outputDirectory, "bit-lift-boundary-repair-classes.csv").bufferedWriter().use { writer ->
        writer.appendLine("liftedBitWidth,branch,baseBoundaryCancellation,liftedBoundaryCancellation,count,resolvedAtSplit,resolvedWithinFourSteps,splitContracting,contractingSplitExceptions,maximumSplitCancellationDebt,meanRepairDepth,maximumRepairDepth,maximumRepairSeed")
        records.forEach { record ->
            writer.appendLine(
                "${record.liftedBitWidth}," +
                    "${if (record.baseBoundaryCancellation > record.liftedBoundaryCancellation) "BASE_ABOVE_BOUNDARY" else "BASE_AT_BOUNDARY"}," +
                    "${record.baseBoundaryCancellation},${record.liftedBoundaryCancellation},${record.count}," +
                    "${record.resolvedAtSplit},${record.resolvedWithinFourSteps},${record.splitContracting}," +
                    "${record.contractingSplitExceptions},${record.maximumSplitCancellationDebt}," +
                    "${record.meanRepairDepth}," +
                    "${record.maximumRepairDepth},${record.maximumRepairSeed}"
            )
        }
    }
}

fun writeRepeatedNibbleLaunchRecords(records: List<RepeatedNibbleLaunchRecord>, outputDirectory: File) {
    outputDirectory.mkdirs()
    File(outputDirectory, "launch-repeated-nibble-family.csv").bufferedWriter().use { writer ->
        writer.appendLine("repeatedNibble,repeatCount,suffixHex,seed,seedHex,bitWidth,oddStepsToLower,totalCancelledBits,maximumCancellationDebt,lowerOddValue,maximumOddPeak,terminalZeroResidueLiftRun")
        records.forEach { record ->
            writer.appendLine(
                "${record.repeatedNibble.toString(16).uppercase()},${record.repeatCount},${record.suffixHex}," +
                    "${record.seed},${record.seedHex},${record.bitWidth},${record.oddStepsToLower}," +
                    "${record.totalCancelledBits},${record.maximumCancellationDebt},${record.lowerOddValue}," +
                    "${record.maximumOddPeak},${record.terminalZeroResidueLiftRun}"
            )
        }
    }
}

fun writeRepeatedNibbleSuffixGrid(records: List<RepeatedNibbleLaunchRecord>, outputDirectory: File) {
    outputDirectory.mkdirs()
    File(outputDirectory, "launch-repeated-nibble-suffix-grid.csv").bufferedWriter().use { writer ->
        writer.appendLine("rank,repeatedNibble,repeatCount,suffixHex,seed,seedHex,bitWidth,oddStepsToLower,totalCancelledBits,maximumCancellationDebt,lowerOddValue,maximumOddPeak")
        records.forEachIndexed { index, record ->
            writer.appendLine(
                "${index + 1},${record.repeatedNibble.toString(16).uppercase()},${record.repeatCount}," +
                    "${record.suffixHex},${record.seed},${record.seedHex},${record.bitWidth}," +
                    "${record.oddStepsToLower},${record.totalCancelledBits},${record.maximumCancellationDebt}," +
                    "${record.lowerOddValue},${record.maximumOddPeak}"
            )
        }
    }
    File(outputDirectory, "launch-repeated-nibble-grid-summary.csv").bufferedWriter().use { writer ->
        writer.appendLine("repeatedNibble,binary,oneBits,records,maximumDelay,maximumDelaySeedHex,maximumDebt,maximumDebtSeedHex,maximumOddPeak,maximumPeakSeedHex")
        records.groupBy { it.repeatedNibble }.toSortedMap().forEach { (nibble, group) ->
            val delay = group.maxBy { it.oddStepsToLower }
            val debt = group.maxBy { it.maximumCancellationDebt }
            val peak = group.maxBy { it.maximumOddPeak }
            writer.appendLine(
                "${nibble.toString(16).uppercase()},${nibble.toString(2).padStart(4, '0')}," +
                    "${nibble.countOneBits()},${group.size},${delay.oddStepsToLower},${delay.seedHex}," +
                    "${debt.maximumCancellationDebt},${debt.seedHex},${peak.maximumOddPeak},${peak.seedHex}"
            )
        }
    }
    File(outputDirectory, "launch-repeated-suffix-grid-summary.csv").bufferedWriter().use { writer ->
        writer.appendLine("suffixHex,binary,trailingOnes,oneBits,records,maximumDelay,maximumDelaySeedHex,maximumDebt,maximumDebtSeedHex,maximumOddPeak,maximumPeakSeedHex")
        records.groupBy { it.suffixHex }.toSortedMap().forEach { (suffix, group) ->
            val suffixValue = suffix.toInt(16)
            val delay = group.maxBy { it.oddStepsToLower }
            val debt = group.maxBy { it.maximumCancellationDebt }
            val peak = group.maxBy { it.maximumOddPeak }
            writer.appendLine(
                "$suffix,${suffixValue.toString(2).padStart(8, '0')}," +
                    "${suffixValue.inv().countTrailingZeroBits()},${suffixValue.countOneBits()},${group.size}," +
                    "${delay.oddStepsToLower},${delay.seedHex},${debt.maximumCancellationDebt},${debt.seedHex}," +
                    "${peak.maximumOddPeak},${peak.seedHex}"
            )
        }
    }
    val splits = analyzeRepeatedPatternBoundarySplits(records)
    File(outputDirectory, "launch-repeated-pattern-boundary-splits.csv").bufferedWriter().use { writer ->
        writer.appendLine("repeatedNibble,suffixHex,baseRepeatCount,liftedRepeatCount,baseSeedHex,liftedSeedHex,firstChangedBit,guaranteedCommonSteps,guaranteedCommonShifts,actualCommonSteps,actualCommonShifts,extraCommonSteps,differenceValuationAfterCommonPrefix,predictedDifferenceValuation,baseNextCancellation,liftedNextCancellation,baseDelay,liftedDelay,delayChange,status")
        splits.forEach { split ->
            writer.appendLine(
                "${split.repeatedNibble.toString(16).uppercase()},${split.suffixHex}," +
                    "${split.baseRepeatCount},${split.liftedRepeatCount},${split.baseSeedHex},${split.liftedSeedHex}," +
                    "${split.firstChangedBit},${split.guaranteedCommonSteps},${split.guaranteedCommonShifts}," +
                    "${split.actualCommonSteps},${split.actualCommonShifts},${split.extraCommonSteps}," +
                    "${split.differenceValuationAfterCommonPrefix},${split.predictedDifferenceValuation}," +
                    "${split.baseNextCancellation ?: ""},${split.liftedNextCancellation ?: ""}," +
                    "${split.baseDelay},${split.liftedDelay},${split.delayChange},${split.status}"
            )
        }
    }
    val resonances = findRepeatedPatternResonances(records)
    File(outputDirectory, "launch-repeated-pattern-resonances.csv").bufferedWriter().use { writer ->
        writer.appendLine("rank,repeatedNibble,suffixHex,repeatCount,seedHex,previousDelay,resonanceDelay,nextDelay,rise,fall,prominence")
        resonances.forEachIndexed { index, resonance ->
            writer.appendLine(
                "${index + 1},${resonance.repeatedNibble.toString(16).uppercase()}," +
                    "${resonance.suffixHex},${resonance.repeatCount},${resonance.seedHex}," +
                    "${resonance.previousDelay},${resonance.resonanceDelay},${resonance.nextDelay}," +
                    "${resonance.rise},${resonance.fall},${resonance.prominence}"
            )
        }
    }
}

object LaunchWidthScan {
    @JvmStatic
    fun main(args: Array<String>) {
        val minimumWidth = System.getProperty("collatz.launch.minimumWidth")?.toInt() ?: 2
        val maximumWidth = System.getProperty("collatz.launch.maximumWidth")?.toInt() ?: 20
        val output = File(System.getProperty("collatz.output") ?: "collatz-out/bit-pattern")
        val records = scanLaunchWidthRecords(minimumWidth, maximumWidth)
        writeLaunchWidthRecords(records, output)
        val liftAudit = scanBitLiftInductionAudit(maximumWidth)
        writeBitLiftInductionCoverage(liftAudit.coverage, output)
        writeBitLiftBoundaryRepairClasses(liftAudit.repairClasses, output)
        val family = scanRepeatedNibbleLaunchFamily(
            repeatedNibble = System.getProperty("collatz.launch.repeatedNibble")?.toInt(16) ?: 0xC,
            suffixHex = System.getProperty("collatz.launch.suffixHex") ?: "67",
            maximumRepeatCount = System.getProperty("collatz.launch.maximumRepeatCount")?.toInt() ?: 12
        )
        writeRepeatedNibbleLaunchRecords(family, output)
        val grid = scanRepeatedNibbleSuffixGrid(
            maximumRepeatCount = System.getProperty("collatz.launch.gridMaximumRepeatCount")?.toInt() ?: 6
        )
        writeRepeatedNibbleSuffixGrid(grid, output)
        val last = records.last()
        println(
            "Launch scan through ${last.bitWidth} bits: longest delay=${last.longestContractionDelay} " +
                "at ${last.longestDelaySeed}, maximum debt=${last.maximumCancellationDebt}"
        )
    }
}

fun runWideCollatzExperiment(
    bitLength: Int = 1_000_000,
    steps: Int = 10_000,
    seed: Long = 0x434F4C4C41545AL,
    sampleEvery: Int = 500
): WideCollatzExperiment {
    require(steps >= 0)
    require(sampleEvery > 0)
    val value = SimdBinaryCollatz.deterministicRandom(bitLength, seed)
    val initialBits = value.bitLength
    var minimumBits = initialBits
    var maximumBits = initialBits
    var firstBelow: Int? = null
    var totalCancelled = 0L
    var maximumCancellation = 0
    var currentSingleRun = 0
    var longestSingleRun = 0
    val histogram = sortedMapOf<Int, Long>()
    val cancellations = IntArray(steps)
    val sourceBitLengths = IntArray(steps)
    val samples = mutableListOf(
        WideCollatzSample(0, initialBits, 0, initialBits, 0.0, value.hammingWeight(), value.fingerprint())
    )

    val started = System.nanoTime()
    for (stepIndex in 1..steps) {
        sourceBitLengths[stepIndex - 1] = value.bitLength
        val step = value.acceleratedOddStepInPlace()
        cancellations[stepIndex - 1] = step.cancelledBits
        totalCancelled += step.cancelledBits
        maximumCancellation = max(maximumCancellation, step.cancelledBits)
        histogram[step.cancelledBits] = (histogram[step.cancelledBits] ?: 0L) + 1L
        currentSingleRun = if (step.cancelledBits == 1) currentSingleRun + 1 else 0
        longestSingleRun = max(longestSingleRun, currentSingleRun)
        minimumBits = minOf(minimumBits, value.bitLength)
        maximumBits = max(maximumBits, value.bitLength)
        if (firstBelow == null && value.bitLength < initialBits) firstBelow = stepIndex

        if (stepIndex % sampleEvery == 0 || stepIndex == steps) {
            samples += WideCollatzSample(
                stepIndex,
                value.bitLength,
                value.bitLength - initialBits,
                maximumBits,
                totalCancelled.toDouble() / stepIndex,
                value.hammingWeight(),
                value.fingerprint()
            )
        }
    }
    val launchProfile = analyzeWideLaunches(cancellations, sourceBitLengths)
    val elapsedMillis = (System.nanoTime() - started) / 1_000_000
    return WideCollatzExperiment(
        bitLength,
        steps,
        seed,
        initialBits,
        value.bitLength,
        minimumBits,
        maximumBits,
        firstBelow,
        totalCancelled,
        maximumCancellation,
        longestSingleRun,
        histogram,
        launchProfile,
        elapsedMillis,
        samples
    )
}

/**
 * For every position, finds the first prefix satisfying `2^K > 3^m`, where
 * `m` is its odd-step count and `K` its total cancellation. Thresholds use
 * exact BigInteger powers, not a floating-point logarithm.
 */
fun analyzeWideLaunches(
    cancellations: IntArray,
    sourceBitLengths: IntArray = IntArray(cancellations.size)
): WideLaunchProfile {
    require(cancellations.size == sourceBitLengths.size)
    require(cancellations.all { it > 0 })
    val requiredShifts = mutableListOf(0)
    var threePower = BigInteger.ONE
    fun required(stepCount: Int): Int {
        while (requiredShifts.size <= stepCount) {
            threePower = threePower.multiply(BigInteger.valueOf(3))
            requiredShifts += threePower.bitLength()
        }
        return requiredShifts[stepCount]
    }

    val delayHistogram = sortedMapOf<Int, Long>()
    val longest = mutableListOf<WideLaunchException>()
    val exceptionOrder = compareByDescending<WideLaunchException> { it.stepsToContractingPrefix }
        .thenByDescending { it.maximumCancellationDebt }
        .thenBy { it.startStep }
    var unresolved = 0
    var maximumDelay = 0
    var globalMaximumDebt = 0
    for (start in cancellations.indices) {
        var totalShifts = 0
        var maximumDebt = 0
        var end = start
        var resolved = false
        while (end < cancellations.size) {
            totalShifts += cancellations[end]
            val length = end - start + 1
            val threshold = required(length)
            maximumDebt = max(maximumDebt, max(0, threshold - totalShifts))
            if (totalShifts >= threshold) {
                val record = WideLaunchException(
                    startStep = start + 1,
                    sourceBitLength = sourceBitLengths[start],
                    stepsToContractingPrefix = length,
                    totalCancelledBits = totalShifts,
                    maximumCancellationDebt = maximumDebt,
                    cancellationWord = cancellations.copyOfRange(start, end + 1).toList()
                )
                delayHistogram[length] = (delayHistogram[length] ?: 0L) + 1L
                maximumDelay = max(maximumDelay, length)
                globalMaximumDebt = max(globalMaximumDebt, maximumDebt)
                if (longest.size < 32 || exceptionOrder.compare(record, longest.last()) < 0) {
                    longest += record
                    longest.sortWith(exceptionOrder)
                    if (longest.size > 32) longest.removeAt(longest.lastIndex)
                }
                resolved = true
                break
            }
            end++
        }
        if (!resolved) unresolved++
    }
    return WideLaunchProfile(
        resolvedStarts = cancellations.size - unresolved,
        unresolvedTailStarts = unresolved,
        delayHistogram = delayHistogram,
        maximumDelay = maximumDelay,
        maximumDebt = globalMaximumDebt,
        longestExceptions = longest
    )
}

fun writeWideCollatzExperiment(experiment: WideCollatzExperiment, outputDirectory: File) {
    outputDirectory.mkdirs()
    File(outputDirectory, "million-bit-packed-summary.csv").bufferedWriter().use { writer ->
        writer.appendLine("metric,value")
        writer.appendLine("requested_bit_length,${experiment.requestedBitLength}")
        writer.appendLine("steps,${experiment.steps}")
        writer.appendLine("seed,${experiment.seed}")
        writer.appendLine("initial_bit_length,${experiment.initialBitLength}")
        writer.appendLine("final_bit_length,${experiment.finalBitLength}")
        writer.appendLine("minimum_bit_length,${experiment.minimumBitLength}")
        writer.appendLine("maximum_bit_length,${experiment.maximumBitLength}")
        writer.appendLine("first_step_below_initial,${experiment.firstStepBelowInitial ?: "none"}")
        writer.appendLine("total_cancelled_bits,${experiment.totalCancelledBits}")
        writer.appendLine("mean_cancellation,${experiment.totalCancelledBits.toDouble() / max(1, experiment.steps)}")
        writer.appendLine("maximum_cancellation,${experiment.maximumCancellation}")
        writer.appendLine("longest_single_cancellation_run,${experiment.longestSingleCancellationRun}")
        writer.appendLine("maximum_local_contraction_delay,${experiment.launchProfile.maximumDelay}")
        writer.appendLine("maximum_local_cancellation_debt,${experiment.launchProfile.maximumDebt}")
        writer.appendLine("resolved_local_launches,${experiment.launchProfile.resolvedStarts}")
        writer.appendLine("unresolved_tail_launches,${experiment.launchProfile.unresolvedTailStarts}")
        writer.appendLine("elapsed_millis,${experiment.elapsedMillis}")
        experiment.cancellationHistogram.forEach { (cancellation, count) ->
            writer.appendLine("cancellation_$cancellation,$count")
        }
    }
    File(outputDirectory, "million-bit-packed-launch-delay.csv").bufferedWriter().use { writer ->
        writer.appendLine("stepsToContractingPrefix,count")
        experiment.launchProfile.delayHistogram.forEach { (delay, count) ->
            writer.appendLine("$delay,$count")
        }
    }
    File(outputDirectory, "million-bit-packed-launch-tail.csv").bufferedWriter().use { writer ->
        writer.appendLine("prefixSteps,observedResolvedStartsStillNoncontracting,observedFraction,exactPrefixSurvivalMass,expectedSurvivingCount,endpointNoncontractingUpperBound")
        val resolved = experiment.launchProfile.resolvedStarts
        val exactSurvival = noncontractingPrefixSurvivalProbabilities(experiment.launchProfile.maximumDelay)
        for (prefixSteps in 1..experiment.launchProfile.maximumDelay) {
            val observed = experiment.launchProfile.delayHistogram.entries
                .sumOf { (delay, count) -> if (delay > prefixSteps) count else 0L }
            val bound = endpointNoncontractingWordProbability(prefixSteps)
            val survival = exactSurvival[prefixSteps - 1]
            writer.appendLine(
                "$prefixSteps,$observed,${observed.toDouble() / max(1, resolved)}," +
                    "$survival,${survival * resolved},$bound"
            )
        }
    }
    File(outputDirectory, "million-bit-packed-launch-exceptions.csv").bufferedWriter().use { writer ->
        writer.appendLine("startStep,sourceBitLength,stepsToContractingPrefix,totalCancelledBits,maximumCancellationDebt,zeroResidueLifts,longestZeroLiftRun,terminalZeroLiftRun,sourceSuffixBinary,cancellationWord")
        experiment.launchProfile.longestExceptions.forEach { launch ->
            val liftProfile = cancellationResidueLiftProfile(launch.cancellationWord)
            writer.appendLine(
                "${launch.startStep},${launch.sourceBitLength},${launch.stepsToContractingPrefix}," +
                    "${launch.totalCancelledBits},${launch.maximumCancellationDebt}," +
                    "${liftProfile.zeroLiftCount},${liftProfile.longestZeroLiftRun}," +
                    "${liftProfile.terminalZeroLiftRun},${liftProfile.sourceSuffixBinary},\"" +
                    launch.cancellationWord.joinToString(" ") + "\""
            )
        }
    }
    File(outputDirectory, "million-bit-packed-samples.csv").bufferedWriter().use { writer ->
        writer.appendLine("step,bit_length,bit_length_delta,maximum_bit_length,mean_cancellation,hamming_weight,fingerprint")
        experiment.samples.forEach { sample ->
            writer.appendLine(
                "${sample.step},${sample.bitLength},${sample.bitLengthDelta},${sample.maximumBitLength}," +
                    "${sample.meanCancellation},${sample.hammingWeight},${sample.fingerprint}"
            )
        }
    }
}

private fun runWideExperimentMain() {
    val bitLength = System.getProperty("collatz.wide.bits")?.toInt() ?: 1_000_000
    val steps = System.getProperty("collatz.wide.steps")?.toInt() ?: 10_000
    val seed = System.getProperty("collatz.wide.seed")?.toLong() ?: 0x434F4C4C41545AL
    val sampleEvery = System.getProperty("collatz.wide.sampleEvery")?.toInt() ?: 500
    val output = File(System.getProperty("collatz.output") ?: "collatz-out/bit-pattern")
    val experiment = runWideCollatzExperiment(bitLength, steps, seed, sampleEvery)
    writeWideCollatzExperiment(experiment, output)
    println(
        "Wide Collatz: ${experiment.initialBitLength} -> ${experiment.finalBitLength} bits in " +
            "${experiment.steps} accelerated steps (${experiment.elapsedMillis} ms), " +
            "mean cancellation=${experiment.totalCancelledBits.toDouble() / max(1, experiment.steps)}"
    )
}

private fun runSingleResolutionMain() {
    val bitLength = System.getProperty("collatz.wide.bits")?.toInt() ?: 1_000_000
    val seed = System.getProperty("collatz.wide.seed")?.toLong() ?: 0x434F4C4C41545AL
    val value = SimdBinaryCollatz.deterministicRandom(bitLength, seed)
    val started = System.nanoTime()
    var steps = 0
    while (!value.isOne) {
        value.acceleratedStepInPlace()
        //println("$value")
        steps++
    }
    val elapsedMillis = (System.nanoTime() - started) / 1_000_000
    println(
        "Wide Collatz resolution: $bitLength random bits reached 1 in " +
            "$steps accelerated steps (${elapsedMillis} ms)"
    )
}

fun main() {
    val key = "resolve"
    when (key) {
        "experiment" -> runWideExperimentMain()
        "resolve" -> runSingleResolutionMain()
        else -> error("Unknown collatz.wide.mode; use 'experiment' or 'resolve'.")
    }
}
