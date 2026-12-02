package org.mavriksc.messin.collatz

import java.io.File
import java.math.BigInteger

private const val DEFAULT_BIT_PATTERN_OUTPUT = "collatz-out/bit-pattern"
private const val DEFAULT_BIT_WIDTH = 16
private const val DEFAULT_MAX_STEPS = 10_000
private const val DEFAULT_LAUNCH_WIDTH = 16

data class BitWindowState(
    val pattern: Int,
    val oneBits: Int,
    val zeroBits: Int,
    val adjacentOnePairs: Int,
    val longestOneRun: Int,
    val trailingZeros: Int,
    val leadingZeros: Int
) {
    val spreadScore: Int
        get() = oneBits - adjacentOnePairs

    val patternHex: String
        get() = pattern.toString(16).uppercase().padStart(1, '0')
}

data class BitPatternSeed(
    val family: String,
    val pattern: Int,
    val position: Int,
    val value: ULong
)

data class BitPatternTransition(
    val family: String,
    val offset: Int,
    val fromPattern: Int,
    val toPattern: Int,
    val moveType: String,
    val count: Int
)

data class AcceleratedOddStep(
    val source: ULong,
    val sourceTrailingOnes: Int,
    val predictedSingleShiftRunLength: Int,
    val selfAddedThreeN: ULong,
    val threeNTrailingOnes: Int,
    val rawThreeNPlusOne: ULong,
    val trailingZeros: Int,
    val destinationOdd: ULong,
    val decreases: Boolean,
    val sourceResidueMod16: Int,
    val destinationResidueMod16: Int,
    val sourceBitLength: Int,
    val destinationBitLength: Int,
    val hammingWeightDelta: Int
)

data class SelfAddBit(
    val position: Int,
    val sourceBit: Int,
    val shiftedSourceBit: Int,
    val carryIn: Int,
    val outputBit: Int,
    val carryOut: Int
)

data class SelfAddStateTransition(
    val previousSourceBit: Int,
    val carryIn: Int,
    val sourceBit: Int,
    val outputBit: Int,
    val nextPreviousSourceBit: Int,
    val carryOut: Int
)

data class TrailingOneEmissionClass(
    val trailingOnesInThreeN: Int,
    val modulus: ULong,
    val sourceResidue: ULong,
    val closedFormMultiplier: Int,
    val frequencyAmongOddInputs: String,
    val sourceSuffixBinary: String,
    val emittedThreeNSuffixBinary: String,
    val selfAddStatePath: String
)

data class EmissionClassTransition(
    val currentTrailingOnes: Int,
    val currentParity: String,
    val destinationConstant: Int,
    val nextTrailingOnes: Int,
    val quotientModulus: ULong,
    val quotientResidue: ULong,
    val quotientSuffixBinary: String,
    val conditionalFrequency: String
)

data class CancellationWordClass(
    val cancellationWord: List<Int>,
    val oddStepCount: Int,
    val totalShifts: Int,
    val modulus: BigInteger,
    val sourceResidue: BigInteger,
    val sourceSuffixBinary: String,
    val frequencyAmongOddInputs: String,
    val affineMultiplier: BigInteger,
    val affineConstant: BigInteger,
    val asymptoticallyContracting: Boolean,
    val minimumTotalShiftsForContraction: Int,
    val cancellationDebt: Int,
    val multiplicativeLog2Growth: Double,
    val minimumSourceForDescent: BigInteger?,
    val exceptionalMemberCount: BigInteger?,
    val everyMemberOfClassDecreases: Boolean,
    val minimumNextCancellationForContraction: Int
)

data class CancellationWordExceptionAudit(
    val cancellationWord: List<Int>,
    val arithmeticExceptionCount: BigInteger,
    val inspectedExceptionCount: Int,
    val auditComplete: Boolean,
    val hitOneBeforeWordCompletedCount: Int,
    val mismatchedCancellationCount: Int,
    val validNonDescendingCount: Int,
    val unexpectedDescendingCount: Int
)

data class ThreeNPlusOneDecomposition(
    val source: ULong,
    val shiftedSource: ULong,
    val selfAddedThreeN: ULong,
    val selfAddBits: List<SelfAddBit>,
    val threeNTrailingOnes: Int,
    val rawThreeNPlusOne: ULong
)

data class AcceleratedOddObservation(
    val seed: BitPatternSeed,
    val oddStepIndex: Int,
    val step: AcceleratedOddStep,
    val consecutiveSingleShiftSteps: Int
)

data class OddResidueClass(
    val sourceResidueMod16: Int,
    val rawResidueMod16: Int,
    val minimumTrailingZeros: Int,
    val trailingZerosAreExact: Boolean,
    val guaranteesAcceleratedDescent: Boolean
)

data class TrailingOneClumpResolution(
    val source: ULong,
    val trailingOnes: Int,
    val singleShiftSteps: Int,
    val valueAfterSingleShiftRun: ULong,
    val terminatingTrailingZeros: Int,
    val requiredTerminatingTrailingZeros: Int,
    val destinationAfterResolution: ULong,
    val blockDecreases: Boolean,
    val bitLengthDelta: Int,
    val hammingWeightDelta: Int
)

/**
 * Exact parametric class for resolving a source of the form `2^r q - 1`.
 * After `r - 1` forced single-shift odd steps, `s = v2(3^r q - 1)`
 * determines the terminating cancellation and the complete block destination.
 */
data class TrailingOneBlockClass(
    val trailingOnes: Int,
    val terminalValuation: Int,
    val oddStepCount: Int,
    val totalShifts: Int,
    val cancellationWord: List<Int>,
    val qModulus: BigInteger,
    val qResidue: BigInteger,
    val sourceMultiplier: BigInteger,
    val destinationNumeratorMultiplier: BigInteger,
    val contractionMargin: BigInteger,
    val asymptoticallyContracting: Boolean,
    val minimumQForDescent: BigInteger?,
    val minimumTerminalValuationForContraction: Int
)

/** One exact refinement of a trailing-one block by the next trailing-one run. */
data class TrailingOneFamilyTransitionClass(
    val sourceTrailingOnes: Int,
    val terminalValuation: Int,
    val destinationTrailingOnes: Int,
    val qModulus: BigInteger,
    val qResidue: BigInteger,
    val destinationQResidue: BigInteger,
    val destinationQStep: BigInteger,
    val sourceQFormula: String,
    val destinationQFormula: String
)

data class TrailingOneFamilyTransitionObservation(
    val source: ULong,
    val sourceTrailingOnes: Int,
    val terminalValuation: Int,
    val sourceQ: ULong,
    val destination: ULong,
    val destinationTrailingOnes: Int,
    val destinationQ: ULong,
    val blockDecreases: Boolean,
    val bitLengthDelta: Int,
    val sourceQResidueMatches: Boolean,
    val sourceCancellationDebt: Int,
    val destinationTerminalValuation: Int?,
    val destinationCancellationDebt: Int?
)

data class TrailingOneBlockPathRecord(
    val seed: ULong,
    val lowerOddValue: ULong,
    val blocksToLower: Int,
    val oddStepsToLower: Int,
    val peakBlockBoundaryValue: ULong,
    val maximumCancellationDebt: Int,
    val maximumConsecutiveRepeatedParameterState: Int,
    val minimumRepeatedStateBoundSlack: Int?,
    val parameterStates: List<Pair<Int, Int>>,
    val cancellationDebts: List<Int>
)

data class RepeatedFamilyStateEscapeBound(
    val trailingOnes: Int,
    val terminalValuation: Int,
    val affineMultiplier: BigInteger,
    val shiftDivisor: BigInteger,
    val affineConstant: BigInteger,
    val pressureValue: BigInteger,
    val pressureTwoAdicValuation: Int,
    val maximumAdditionalConsecutiveRepeats: Int
)

data class FamilyParameterState(
    val trailingOnes: Int,
    val terminalValuation: Int
) : Comparable<FamilyParameterState> {
    override fun compareTo(other: FamilyParameterState): Int =
        compareValuesBy(this, other, FamilyParameterState::trailingOnes, FamilyParameterState::terminalValuation)

    override fun toString(): String = "$trailingOnes:$terminalValuation"
}

data class FamilyAffineMap(
    val multiplier: BigInteger,
    val constant: BigInteger,
    val divisor: BigInteger
)

data class FamilyCycleAudit(
    val states: List<FamilyParameterState>,
    val affineMap: FamilyAffineMap,
    val status: String,
    val candidateQ: BigInteger?,
    val candidateSource: BigInteger?,
    val exactCycle: Boolean,
    val detail: String
)

data class InductiveDescentCertificate(
    val seed: ULong,
    val steps: List<AcceleratedOddStep>,
    val lowerOddValue: ULong,
    val cancellationWordClass: CancellationWordClass
)

data class LaunchRecord(
    val seed: ULong,
    val seedBinary: String,
    val lowerOddValue: ULong,
    val oddStepsToLower: Int,
    val rawStepsThroughLowerOdd: Int,
    val cancellationWordToLower: List<Int>,
    val descentClassModulus: BigInteger,
    val descentClassResidue: BigInteger,
    val descentThreshold: BigInteger,
    val peakRawBeforeLower: ULong,
    val intrinsicPeakToSeedRatio: Double,
    val maximumCancellationDebt: Int,
    val maximumMultiplicativeLog2Growth: Double,
    val maximumPressurePrefix: List<Int>,
    val maximumPressureSourceSuffixBinary: String,
    val firstContractingPrefixOddSteps: Int,
    val contractingPrefixToLowerGap: Int,
    val inheritedRawStepsToOne: Int,
    val totalOddStepsToOne: Int,
    val totalRawStepsToOne: Int,
    val peakRawValue: ULong,
    val peakOddValue: ULong,
    val peakBitGrowth: Int,
    val peakToSeedRatio: Double,
    val isTotalPathRecord: Boolean = false,
    val isPeakValueRecord: Boolean = false,
    val isRelativeExcursionRecord: Boolean = false,
    val isDescentDelayRecord: Boolean = false,
    val isIntrinsicExcursionRecord: Boolean = false
)

data class LaunchConditionSummary(
    val cancellationWord: List<Int>,
    val count: Int,
    val sourceSuffixBinary: String,
    val descentThreshold: BigInteger,
    val maximumRawStepsToOne: Int,
    val longestPathSeed: ULong,
    val maximumPeakValue: ULong,
    val highestPeakSeed: ULong,
    val maximumPeakToSeedRatio: Double,
    val highestRelativeExcursionSeed: ULong
)

data class LaunchPrefixSummary(
    val cancellationPrefix: List<Int>,
    val count: Int,
    val sourceSuffixBinary: String,
    val maximumOddStepsToLower: Int,
    val slowestDescentSeed: ULong,
    val maximumIntrinsicPeak: ULong,
    val highestIntrinsicPeakSeed: ULong,
    val maximumIntrinsicPeakToSeedRatio: Double,
    val highestIntrinsicExcursionSeed: ULong,
    val maximumCancellationDebt: Int,
    val highestDebtSeed: ULong,
    val maximumMultiplicativeLog2Growth: Double,
    val highestPressureSeed: ULong
)

enum class ResidueCoverageStatus {
    SPLIT,
    CERTIFIED,
    OPEN
}

data class ResidueCoverageNode(
    val id: String,
    val parentId: String?,
    val branchBit: Int?,
    val width: Int,
    val residue: ULong,
    val modulus: ULong,
    val suffixBinary: String,
    val twoAdicLimit: String?,
    val status: ResidueCoverageStatus,
    val representativeSeed: ULong,
    val solvedOneException: Boolean,
    val lowerOddValue: ULong?,
    val certificateSteps: List<AcceleratedOddStep>,
    val cancellationWord: List<Int>,
    val certificateWidth: Int?,
    val certificateResidue: BigInteger?,
    val certificateModulus: BigInteger?,
    val contractionMargin: BigInteger?,
    val reason: String
)

data class ResidueCoverageTree(
    val maximumWidth: Int,
    val nodes: List<ResidueCoverageNode>,
    val certifiedOddSlots: BigInteger,
    val openOddSlots: BigInteger,
    val totalOddSlots: BigInteger
) {
    val certifiedLeaves: Int
        get() = nodes.count { it.status == ResidueCoverageStatus.CERTIFIED }

    val openLeaves: Int
        get() = nodes.count { it.status == ResidueCoverageStatus.OPEN }

    val persistentAllOnesNodes: Int
        get() = nodes.count { it.twoAdicLimit == "-1" }
}

private data class TransitionKey(
    val family: String,
    val offset: Int,
    val fromPattern: Int,
    val toPattern: Int,
    val moveType: String
)

/**
 * The 4-bit state at [offset], with bit zero as the least significant bit.
 * Values outside the selected width are deliberately ignored.
 */
fun bitWindowState(value: ULong, offset: Int): BitWindowState {
    require(offset >= 0) { "Window offset must be non-negative." }
    val pattern = ((value shr offset) and 0xFUL).toInt()
    val bits = (0 until 4).map { (pattern shr it) and 1 }
    val oneBits = bits.count { it == 1 }
    val adjacentOnePairs = (0 until 3).count { bits[it] == 1 && bits[it + 1] == 1 }
    var longestOneRun = 0
    var currentRun = 0
    bits.forEach { bit ->
        currentRun = if (bit == 1) currentRun + 1 else 0
        longestOneRun = maxOf(longestOneRun, currentRun)
    }

    return BitWindowState(
        pattern = pattern,
        oneBits = oneBits,
        zeroBits = 4 - oneBits,
        adjacentOnePairs = adjacentOnePairs,
        longestOneRun = longestOneRun,
        trailingZeros = pattern.countTrailingZeroBits().coerceAtMost(4),
        leadingZeros = (3 downTo 0).takeWhile { bit -> (pattern and (1 shl bit)) == 0 }.size
    )
}

fun repeatedNibbleSeeds(width: Int = DEFAULT_BIT_WIDTH): List<BitPatternSeed> {
    require(width in 4..64 && width % 4 == 0) { "Width must be a positive multiple of four up to 64." }
    return (1..15).flatMap { pattern ->
        (4..width step 4).map { repeatedWidth ->
            var value = 0UL
            repeat(repeatedWidth / 4) { value = (value shl 4) or pattern.toULong() }
            BitPatternSeed("repeated", pattern, repeatedWidth, value)
        }
    }
}

fun slidingNibbleSeeds(width: Int = DEFAULT_BIT_WIDTH): List<BitPatternSeed> {
    require(width in 4..64 && width % 4 == 0) { "Width must be a positive multiple of four up to 64." }
    return (1..15).flatMap { pattern ->
        (0..width - 4).map { offset ->
            BitPatternSeed("sliding", pattern, offset, pattern.toULong() shl offset)
        }
    }
}

private fun moveType(value: ULong): String = when {
    value and 1UL == 0UL -> "right-shift"
    else -> "odd-jump"
}

private fun nextValue(value: ULong): ULong = if (value and 1UL == 0UL) value shr 1 else value * 3UL + 1UL

fun bitLength(value: ULong): Int = if (value == 0UL) 1 else ULong.SIZE_BITS - value.countLeadingZeroBits()

fun trailingOneCount(value: ULong): Int = value.inv().countTrailingZeroBits()

fun selfAddStateTransitions(): List<SelfAddStateTransition> = buildList {
    for (previousSourceBit in 0..1) {
        for (carryIn in 0..1) {
            for (sourceBit in 0..1) {
                val sum = previousSourceBit + carryIn + sourceBit
                add(
                    SelfAddStateTransition(
                        previousSourceBit = previousSourceBit,
                        carryIn = carryIn,
                        sourceBit = sourceBit,
                        outputBit = sum and 1,
                        nextPreviousSourceBit = sourceBit,
                        carryOut = sum shr 1
                    )
                )
            }
        }
    }
}

/**
 * Partitions odd values by the exact trailing-one run emitted by 3n.
 * For each k, 3n + 1 = 2^k (mod 2^(k+1)) has one odd solution. Its closed
 * form is (2^k - 1) / 3 for even k and (5*2^k - 1) / 3 for odd k.
 */
fun trailingOneEmissionClasses(maxTrailingOnes: Int = DEFAULT_BIT_WIDTH): List<TrailingOneEmissionClass> {
    require(maxTrailingOnes in 1..60) { "Trailing-one classes support lengths from 1 through 60." }

    return (1..maxTrailingOnes).map { trailingOnes ->
        val powerOfTwo = 1UL shl trailingOnes
        val modulus = powerOfTwo shl 1
        val closedFormMultiplier = if (trailingOnes % 2 == 0) 1 else 5
        val sourceResidue = (closedFormMultiplier.toULong() * powerOfTwo - 1UL) / 3UL
        val decomposition = decomposeThreeNPlusOne(sourceResidue)
        val relevantBits = decomposition.selfAddBits.take(trailingOnes + 1)
        val statePath = relevantBits.joinToString(" -> ") { bit ->
            "${bit.shiftedSourceBit}${bit.carryIn}/${bit.outputBit}"
        }
        val mask = modulus - 1UL
        TrailingOneEmissionClass(
            trailingOnesInThreeN = trailingOnes,
            modulus = modulus,
            sourceResidue = sourceResidue,
            closedFormMultiplier = closedFormMultiplier,
            frequencyAmongOddInputs = "1/$powerOfTwo",
            sourceSuffixBinary = sourceResidue.toString(2).padStart(trailingOnes + 1, '0'),
            emittedThreeNSuffixBinary = (decomposition.selfAddedThreeN and mask)
                .toString(2)
                .padStart(trailingOnes + 1, '0'),
            selfAddStatePath = statePath
        )
    }
}

private fun inverseOfThreeModuloPowerOfTwo(bitCount: Int): ULong {
    val modulus = 1UL shl bitCount
    return if (bitCount % 2 == 0) {
        (2UL * modulus + 1UL) / 3UL
    } else {
        (modulus + 1UL) / 3UL
    }
}

private fun multiplyModulo(left: ULong, right: ULong, modulus: ULong): ULong {
    var result = 0UL
    var addend = left % modulus
    var multiplier = right
    while (multiplier > 0UL) {
        if (multiplier and 1UL == 1UL) result = (result + addend) % modulus
        addend = (addend shl 1) % modulus
        multiplier = multiplier shr 1
    }
    return result
}

/**
 * Once a k-bit cancellation suffix is consumed, n = r_k + 2^(k+1)q maps to
 * 6q + 1 for even k and 6q + 5 for odd k. Each requested next cancellation
 * length then selects one residue of q modulo 2^nextK.
 */
fun emissionClassTransitions(
    maxCurrentTrailingOnes: Int = DEFAULT_BIT_WIDTH,
    maxNextTrailingOnes: Int = DEFAULT_BIT_WIDTH
): List<EmissionClassTransition> {
    require(maxCurrentTrailingOnes in 1..60)
    require(maxNextTrailingOnes in 1..60)
    val nextClasses = trailingOneEmissionClasses(maxNextTrailingOnes)

    return (1..maxCurrentTrailingOnes).flatMap { currentTrailingOnes ->
        val destinationConstant = if (currentTrailingOnes % 2 == 0) 1 else 5
        nextClasses.map { nextClass ->
            val modulus = 1UL shl nextClass.trailingOnesInThreeN
            val halfDifference = (
                nextClass.sourceResidue + 2UL * modulus - destinationConstant.toULong()
                ) / 2UL % modulus
            val quotientResidue = multiplyModulo(
                inverseOfThreeModuloPowerOfTwo(nextClass.trailingOnesInThreeN),
                halfDifference,
                modulus
            )
            EmissionClassTransition(
                currentTrailingOnes = currentTrailingOnes,
                currentParity = if (currentTrailingOnes % 2 == 0) "even" else "odd",
                destinationConstant = destinationConstant,
                nextTrailingOnes = nextClass.trailingOnesInThreeN,
                quotientModulus = modulus,
                quotientResidue = quotientResidue,
                quotientSuffixBinary = quotientResidue.toString(2)
                    .padStart(nextClass.trailingOnesInThreeN, '0'),
                conditionalFrequency = "1/$modulus"
            )
        }
    }
}

/**
 * Returns the unique odd residue that realizes a finite sequence of exact
 * cancellation lengths. If K is their sum, the class is modulo 2^(K+1) and
 * occupies exactly 1/2^K of the odd 2-adic inputs.
 */
fun cancellationWordClass(cancellationWord: List<Int>): CancellationWordClass {
    require(cancellationWord.isNotEmpty()) { "A cancellation word must contain at least one step." }
    require(cancellationWord.all { it > 0 }) { "Cancellation lengths must be positive." }
    val totalShifts = cancellationWord.sum()
    var exactConstant = BigInteger.ZERO
    var exactPrecedingShifts = 0
    cancellationWord.forEach { cancellation ->
        exactConstant = exactConstant.multiply(BigInteger.valueOf(3))
            .add(BigInteger.ONE.shiftLeft(exactPrecedingShifts))
        exactPrecedingShifts += cancellation
    }
    val modulus = BigInteger.ONE.shiftLeft(totalShifts + 1)
    val target = BigInteger.ONE.shiftLeft(totalShifts)
    val affineMultiplier = BigInteger.valueOf(3).pow(cancellationWord.size)
    val rightHandSide = target.subtract(exactConstant).mod(modulus)
    val sourceResidue = affineMultiplier.modInverse(modulus)
        .multiply(rightHandSide)
        .mod(modulus)
    val shiftDivisor = BigInteger.ONE.shiftLeft(totalShifts)
    val contractionMargin = shiftDivisor.subtract(affineMultiplier)
    val minimumTotalShiftsForContraction = affineMultiplier.bitLength()
    val cancellationDebt = maxOf(0, minimumTotalShiftsForContraction - totalShifts)
    val multiplicativeLog2Growth = cancellationWord.size * kotlin.math.log2(3.0) - totalShifts
    val minimumSourceForDescent = contractionMargin.takeIf { it.signum() > 0 }
        ?.let { exactConstant.divide(it).add(BigInteger.ONE) }
    val smallestNonterminalMember = if (sourceResidue <= BigInteger.ONE) sourceResidue.add(modulus) else sourceResidue
    val exceptionalMemberCount = minimumSourceForDescent?.let { minimum ->
        if (smallestNonterminalMember >= minimum) {
            BigInteger.ZERO
        } else {
            minimum.subtract(BigInteger.ONE).subtract(smallestNonterminalMember)
                .divide(modulus)
                .add(BigInteger.ONE)
        }
    }
    val everyMemberDecreases = exceptionalMemberCount == BigInteger.ZERO
    val nextThreePower = affineMultiplier.multiply(BigInteger.valueOf(3))
    var minimumNextCancellation = 1
    while (BigInteger.ONE.shiftLeft(totalShifts + minimumNextCancellation) <= nextThreePower) {
        minimumNextCancellation++
    }

    return CancellationWordClass(
        cancellationWord = cancellationWord,
        oddStepCount = cancellationWord.size,
        totalShifts = totalShifts,
        modulus = modulus,
        sourceResidue = sourceResidue,
        sourceSuffixBinary = sourceResidue.toString(2).padStart(totalShifts + 1, '0'),
        frequencyAmongOddInputs = "1/${BigInteger.ONE.shiftLeft(totalShifts)}",
        affineMultiplier = affineMultiplier,
        affineConstant = exactConstant,
        asymptoticallyContracting = contractionMargin.signum() > 0,
        minimumTotalShiftsForContraction = minimumTotalShiftsForContraction,
        cancellationDebt = cancellationDebt,
        multiplicativeLog2Growth = multiplicativeLog2Growth,
        minimumSourceForDescent = minimumSourceForDescent,
        exceptionalMemberCount = exceptionalMemberCount,
        everyMemberOfClassDecreases = everyMemberDecreases,
        minimumNextCancellationForContraction = minimumNextCancellation
    )
}

fun auditCancellationWordExceptions(
    wordClass: CancellationWordClass,
    maximumExceptionsToInspect: Int = 10_000
): CancellationWordExceptionAudit {
    require(wordClass.asymptoticallyContracting) { "Only contracting words have a finite descent threshold." }
    require(maximumExceptionsToInspect > 0)
    val threshold = wordClass.minimumSourceForDescent ?: error("Missing descent threshold")
    val arithmeticExceptionCount = wordClass.exceptionalMemberCount ?: error("Missing exception count")
    var source = if (wordClass.sourceResidue <= BigInteger.ONE) {
        wordClass.sourceResidue.add(wordClass.modulus)
    } else {
        wordClass.sourceResidue
    }
    var inspected = 0
    var hitOneEarly = 0
    var mismatchedCancellation = 0
    var validNonDescending = 0
    var unexpectedDescending = 0
    while (source < threshold && inspected < maximumExceptionsToInspect) {
        var current = source
        var completed = true
        for (expectedCancellation in wordClass.cancellationWord) {
            if (current == BigInteger.ONE) {
                hitOneEarly++
                completed = false
                break
            }
            val raw = current.multiply(BigInteger.valueOf(3)).add(BigInteger.ONE)
            val actualCancellation = raw.lowestSetBit
            if (actualCancellation != expectedCancellation) {
                mismatchedCancellation++
                completed = false
                break
            }
            current = raw.shiftRight(actualCancellation)
        }
        if (completed) {
            if (current >= source) validNonDescending++ else unexpectedDescending++
        }
        inspected++
        source = source.add(wordClass.modulus)
    }
    return CancellationWordExceptionAudit(
        cancellationWord = wordClass.cancellationWord,
        arithmeticExceptionCount = arithmeticExceptionCount,
        inspectedExceptionCount = inspected,
        auditComplete = BigInteger.valueOf(inspected.toLong()) == arithmeticExceptionCount,
        hitOneBeforeWordCompletedCount = hitOneEarly,
        mismatchedCancellationCount = mismatchedCancellation,
        validNonDescendingCount = validNonDescending,
        unexpectedDescendingCount = unexpectedDescending
    )
}

/** All cancellation prefixes through [maxOddSteps] whose affine multiplier has not yet contracted. */
fun nonContractingCancellationWords(maxOddSteps: Int = 12): List<CancellationWordClass> {
    require(maxOddSteps > 0) { "Frontier depth must be positive." }
    val result = mutableListOf<CancellationWordClass>()

    fun visit(prefix: List<Int>) {
        if (prefix.size >= maxOddSteps) return
        var nextCancellation = 1
        while (true) {
            val child = cancellationWordClass(prefix + nextCancellation)
            if (child.asymptoticallyContracting) break
            result += child
            visit(child.cancellationWord)
            nextCancellation++
        }
    }

    visit(emptyList())
    return result.sortedWith(
        compareBy<CancellationWordClass> { it.oddStepCount }
            .thenBy { it.totalShifts }
            .thenBy { it.cancellationWord.joinToString(",") }
    )
}

/**
 * Decomposes 3n + 1 into the literal bit operations n + (n << 1), then +1.
 * For odd n, +1 clears every trailing one in 3n and sets the next zero bit.
 */
fun decomposeThreeNPlusOne(value: ULong): ThreeNPlusOneDecomposition {
    require(value > 0UL) { "The 3n + 1 decomposition requires a positive value." }
    require(value <= (ULong.MAX_VALUE - 1UL) / 3UL) { "3n + 1 would overflow ULong for $value." }

    val shifted = value shl 1
    val threeN = shifted + value
    var carry = 0
    var reconstructed = 0UL
    val trace = buildList {
        for (position in 0..bitLength(threeN)) {
            val sourceBit = ((value shr position) and 1UL).toInt()
            val shiftedSourceBit = if (position == 0) 0 else ((value shr (position - 1)) and 1UL).toInt()
            val carryIn = carry
            val sum = sourceBit + shiftedSourceBit + carryIn
            val outputBit = sum and 1
            carry = sum shr 1
            if (outputBit == 1) reconstructed = reconstructed or (1UL shl position)
            add(SelfAddBit(position, sourceBit, shiftedSourceBit, carryIn, outputBit, carry))
        }
    }
    check(reconstructed == threeN) { "Self-add trace did not reconstruct 3n for $value." }
    check(carry == 0) { "Self-add trace ended with an unconsumed carry for $value." }

    val trailingOnes = trailingOneCount(threeN)
    val raw = threeN + 1UL
    return ThreeNPlusOneDecomposition(
        source = value,
        shiftedSource = shifted,
        selfAddedThreeN = threeN,
        selfAddBits = trace,
        threeNTrailingOnes = trailingOnes,
        rawThreeNPlusOne = raw
    )
}

fun acceleratedOddStep(value: ULong): AcceleratedOddStep {
    require(value > 0UL && value and 1UL == 1UL) { "Accelerated steps require a positive odd value." }
    require(value <= (ULong.MAX_VALUE - 1UL) / 3UL) { "3n + 1 would overflow ULong for $value." }

    val decomposition = decomposeThreeNPlusOne(value)
    val raw = decomposition.rawThreeNPlusOne
    val trailingZeros = raw.countTrailingZeroBits()
    val destination = raw shr trailingZeros
    return AcceleratedOddStep(
        source = value,
        sourceTrailingOnes = trailingOneCount(value),
        predictedSingleShiftRunLength = trailingOneCount(value) - 1,
        selfAddedThreeN = decomposition.selfAddedThreeN,
        threeNTrailingOnes = decomposition.threeNTrailingOnes,
        rawThreeNPlusOne = raw,
        trailingZeros = trailingZeros,
        destinationOdd = destination,
        decreases = destination < value,
        sourceResidueMod16 = (value and 0xFUL).toInt(),
        destinationResidueMod16 = (destination and 0xFUL).toInt(),
        sourceBitLength = bitLength(value),
        destinationBitLength = bitLength(destination),
        hammingWeightDelta = destination.countOneBits() - value.countOneBits()
    )
}

/** Exact modulo-16 partition for odd n. The 5 class may have more than four trailing zeros. */
fun oddResidueClasses(): List<OddResidueClass> = (1..15 step 2).map { residue ->
    val raw = residue * 3 + 1
    val rawResidue = raw and 0xF
    val exact = rawResidue != 0
    val minimumTrailingZeros = if (exact) raw.countTrailingZeroBits() else 4
    OddResidueClass(
        sourceResidueMod16 = residue,
        rawResidueMod16 = rawResidue,
        minimumTrailingZeros = minimumTrailingZeros,
        trailingZerosAreExact = exact,
        guaranteesAcceleratedDescent = minimumTrailingZeros >= 2
    )
}

fun collectAcceleratedOddObservations(
    seeds: List<BitPatternSeed>,
    maxOddSteps: Int = DEFAULT_MAX_STEPS
): List<AcceleratedOddObservation> {
    require(maxOddSteps > 0) { "Maximum odd step count must be positive." }

    return buildList {
        seeds.forEach { seed ->
            var value = seed.value shr seed.value.countTrailingZeroBits()
            var oddStepIndex = 0
            var consecutiveSingleShiftSteps = 0
            while (value != 1UL && oddStepIndex < maxOddSteps) {
                val step = acceleratedOddStep(value)
                consecutiveSingleShiftSteps =
                    if (step.trailingZeros == 1) consecutiveSingleShiftSteps + 1 else 0
                add(
                    AcceleratedOddObservation(
                        seed = seed,
                        oddStepIndex = oddStepIndex,
                        step = step,
                        consecutiveSingleShiftSteps = consecutiveSingleShiftSteps
                    )
                )
                value = step.destinationOdd
                oddStepIndex++
            }
        }
    }
}

/**
 * Resolves the complete expanding run forced by a trailing clump of one bits,
 * followed by the first accelerated step that absorbs at least two shifts.
 */
fun resolveTrailingOneClump(value: ULong): TrailingOneClumpResolution {
    require(value > 1UL && value and 1UL == 1UL) { "Clump resolution requires an odd value above one." }

    val trailingOnes = trailingOneCount(value)
    val singleShiftSteps = trailingOnes - 1
    var current = value
    repeat(singleShiftSteps) {
        val step = acceleratedOddStep(current)
        check(step.trailingZeros == 1) { "Trailing-one run ended earlier than predicted for $value." }
        current = step.destinationOdd
    }

    val terminatingStep = acceleratedOddStep(current)
    check(terminatingStep.trailingZeros >= 2) { "Trailing-one run did not end in a descending step for $value." }
    val destination = terminatingStep.destinationOdd
    var requiredTrailingZeros = 1
    while ((terminatingStep.rawThreeNPlusOne shr requiredTrailingZeros) >= value) {
        requiredTrailingZeros++
    }
    return TrailingOneClumpResolution(
        source = value,
        trailingOnes = trailingOnes,
        singleShiftSteps = singleShiftSteps,
        valueAfterSingleShiftRun = current,
        terminatingTrailingZeros = terminatingStep.trailingZeros,
        requiredTerminatingTrailingZeros = requiredTrailingZeros,
        destinationAfterResolution = destination,
        blockDecreases = destination < value,
        bitLengthDelta = bitLength(destination) - bitLength(value),
        hammingWeightDelta = destination.countOneBits() - value.countOneBits()
    )
}

fun minimumTerminalValuationForTrailingOneContraction(trailingOnes: Int): Int {
    require(trailingOnes > 0)
    val threePower = BigInteger.valueOf(3).pow(trailingOnes)
    var terminalValuation = 1
    while (BigInteger.ONE.shiftLeft(trailingOnes + terminalValuation) <= threePower) {
        terminalValuation++
    }
    return terminalValuation
}

/**
 * Partition the odd cofactor `q` by the exact value
 * `s = v2(3^r q - 1)`.  The source and destination are
 *
 * `n = 2^r q - 1`
 * `B(n) = (3^r q - 1) / 2^s`.
 */
fun trailingOneBlockClass(trailingOnes: Int, terminalValuation: Int): TrailingOneBlockClass {
    require(trailingOnes > 0)
    require(terminalValuation > 0)
    val threePower = BigInteger.valueOf(3).pow(trailingOnes)
    val qModulus = BigInteger.ONE.shiftLeft(terminalValuation + 1)
    val terminalBit = BigInteger.ONE.shiftLeft(terminalValuation)
    val qResidue = threePower.modInverse(qModulus)
        .multiply(terminalBit.add(BigInteger.ONE))
        .mod(qModulus)
    val totalShifts = trailingOnes + terminalValuation
    val contractionMargin = BigInteger.ONE.shiftLeft(totalShifts).subtract(threePower)
    val minimumQForDescent = contractionMargin.takeIf { it.signum() > 0 }
        ?.let { terminalBit.subtract(BigInteger.ONE).divide(it).add(BigInteger.ONE) }

    return TrailingOneBlockClass(
        trailingOnes = trailingOnes,
        terminalValuation = terminalValuation,
        oddStepCount = trailingOnes,
        totalShifts = totalShifts,
        cancellationWord = List(trailingOnes - 1) { 1 } + (terminalValuation + 1),
        qModulus = qModulus,
        qResidue = qResidue,
        sourceMultiplier = BigInteger.ONE.shiftLeft(trailingOnes),
        destinationNumeratorMultiplier = threePower,
        contractionMargin = contractionMargin,
        asymptoticallyContracting = contractionMargin.signum() > 0,
        minimumQForDescent = minimumQForDescent,
        minimumTerminalValuationForContraction =
            minimumTerminalValuationForTrailingOneContraction(trailingOnes)
    )
}

/**
 * Fixing the next trailing-one count `r'` refines `q` to one residue modulo
 * `2^(s+r'+1)`. If `q = q0 + 2^(s+r'+1)t`, then
 * `q' = q0' + 2*3^r*t` exactly.
 */
fun trailingOneFamilyTransitionClass(
    sourceTrailingOnes: Int,
    terminalValuation: Int,
    destinationTrailingOnes: Int
): TrailingOneFamilyTransitionClass {
    require(sourceTrailingOnes > 0)
    require(terminalValuation > 0)
    require(destinationTrailingOnes > 0)
    val threePower = BigInteger.valueOf(3).pow(sourceTrailingOnes)
    val terminalPower = BigInteger.ONE.shiftLeft(terminalValuation)
    val destinationRunPower = BigInteger.ONE.shiftLeft(destinationTrailingOnes)
    val qModulus = BigInteger.ONE.shiftLeft(terminalValuation + destinationTrailingOnes + 1)
    val target = BigInteger.ONE.add(
        terminalPower.multiply(destinationRunPower.subtract(BigInteger.ONE))
    )
    val qResidue = threePower.modInverse(qModulus).multiply(target).mod(qModulus)
    val destinationDivisor = BigInteger.ONE.shiftLeft(terminalValuation + destinationTrailingOnes)
    val destinationQResidue = threePower.multiply(qResidue)
        .add(terminalPower)
        .subtract(BigInteger.ONE)
        .divide(destinationDivisor)
    val destinationQStep = threePower.shiftLeft(1)

    check(qResidue.testBit(0))
    check(destinationQResidue.testBit(0))
    return TrailingOneFamilyTransitionClass(
        sourceTrailingOnes = sourceTrailingOnes,
        terminalValuation = terminalValuation,
        destinationTrailingOnes = destinationTrailingOnes,
        qModulus = qModulus,
        qResidue = qResidue,
        destinationQResidue = destinationQResidue,
        destinationQStep = destinationQStep,
        sourceQFormula = "$qResidue + $qModulus*t",
        destinationQFormula = "$destinationQResidue + $destinationQStep*t"
    )
}

fun observeTrailingOneFamilyTransition(source: ULong): TrailingOneFamilyTransitionObservation {
    require(source > 1UL && source and 1UL == 1UL)
    require(source < ULong.MAX_VALUE) { "The cofactor formula needs source + 1 without overflow." }
    val sourceTrailingOnes = trailingOneCount(source)
    val sourceQ = (source + 1UL) shr sourceTrailingOnes
    val resolution = resolveTrailingOneClump(source)
    val terminalValuation = resolution.terminatingTrailingZeros - 1
    val destination = resolution.destinationAfterResolution
    val destinationTrailingOnes = trailingOneCount(destination)
    val destinationQ = (destination + 1UL) shr destinationTrailingOnes
    val transitionClass = trailingOneFamilyTransitionClass(
        sourceTrailingOnes,
        terminalValuation,
        destinationTrailingOnes
    )
    val sourceCancellationDebt = maxOf(
        0,
        minimumTerminalValuationForTrailingOneContraction(sourceTrailingOnes) - terminalValuation
    )
    val destinationTerminalValuation = destination.takeIf { it > 1UL }
        ?.let { resolveTrailingOneClump(it).terminatingTrailingZeros - 1 }
    val destinationCancellationDebt = destinationTerminalValuation?.let {
        maxOf(
            0,
            minimumTerminalValuationForTrailingOneContraction(destinationTrailingOnes) - it
        )
    }

    return TrailingOneFamilyTransitionObservation(
        source = source,
        sourceTrailingOnes = sourceTrailingOnes,
        terminalValuation = terminalValuation,
        sourceQ = sourceQ,
        destination = destination,
        destinationTrailingOnes = destinationTrailingOnes,
        destinationQ = destinationQ,
        blockDecreases = destination < source,
        bitLengthDelta = bitLength(destination) - bitLength(source),
        sourceQResidueMatches = sourceQ.toString().toBigInteger().mod(transitionClass.qModulus) ==
            transitionClass.qResidue,
        sourceCancellationDebt = sourceCancellationDebt,
        destinationTerminalValuation = destinationTerminalValuation,
        destinationCancellationDebt = destinationCancellationDebt
    )
}

/**
 * For a noncontracting repeated `(r,s)` state, put
 * `A=3^r`, `D=2^(r+s)`, `C=2^s-1`, and `F(q)=(A-D)q+C`.
 * Every additional repeat requires another factor `D` in `F(q)` because
 * `D*F(q') = A*F(q)` and `A` is odd.
 */
fun repeatedFamilyStateEscapeBound(
    trailingOnes: Int,
    terminalValuation: Int,
    q: BigInteger
): RepeatedFamilyStateEscapeBound {
    require(trailingOnes > 0)
    require(terminalValuation > 0)
    require(q.signum() > 0)
    val affineMultiplier = BigInteger.valueOf(3).pow(trailingOnes)
    val shiftDivisor = BigInteger.ONE.shiftLeft(trailingOnes + terminalValuation)
    require(affineMultiplier > shiftDivisor) { "Only noncontracting family states need an escape bound." }
    val affineConstant = BigInteger.ONE.shiftLeft(terminalValuation).subtract(BigInteger.ONE)
    val pressureValue = affineMultiplier.subtract(shiftDivisor).multiply(q).add(affineConstant)
    val valuation = pressureValue.lowestSetBit
    check(valuation >= 0)
    return RepeatedFamilyStateEscapeBound(
        trailingOnes = trailingOnes,
        terminalValuation = terminalValuation,
        affineMultiplier = affineMultiplier,
        shiftDivisor = shiftDivisor,
        affineConstant = affineConstant,
        pressureValue = pressureValue,
        pressureTwoAdicValuation = valuation,
        maximumAdditionalConsecutiveRepeats = valuation / (trailingOnes + terminalValuation)
    )
}

fun familyStateEdgeAffineMap(
    source: FamilyParameterState,
    destination: FamilyParameterState
): FamilyAffineMap = FamilyAffineMap(
    multiplier = BigInteger.valueOf(3).pow(source.trailingOnes),
    constant = BigInteger.ONE.shiftLeft(source.terminalValuation).subtract(BigInteger.ONE),
    divisor = BigInteger.ONE.shiftLeft(source.terminalValuation + destination.trailingOnes)
)

fun composeFamilyCycle(states: List<FamilyParameterState>): FamilyAffineMap {
    require(states.isNotEmpty())
    var composed = FamilyAffineMap(BigInteger.ONE, BigInteger.ZERO, BigInteger.ONE)
    states.indices.forEach { index ->
        val edge = familyStateEdgeAffineMap(states[index], states[(index + 1) % states.size])
        composed = FamilyAffineMap(
            multiplier = edge.multiplier.multiply(composed.multiplier),
            constant = edge.multiplier.multiply(composed.constant)
                .add(edge.constant.multiply(composed.divisor)),
            divisor = edge.divisor.multiply(composed.divisor)
        )
    }
    return composed
}

private fun canonicalFamilyCycleKey(states: List<FamilyParameterState>): String =
    states.indices.minOf { offset ->
        states.indices.joinToString("|") { states[(it + offset) % states.size].toString() }
    }

fun auditFamilyCycle(states: List<FamilyParameterState>): FamilyCycleAudit {
    val affineMap = composeFamilyCycle(states)
    val fixedPointDivisor = affineMap.divisor.subtract(affineMap.multiplier)
    if (fixedPointDivisor.signum() <= 0) {
        return FamilyCycleAudit(
            states,
            affineMap,
            "NONCONTRACTING_NO_POSITIVE_FIXED_POINT",
            null,
            null,
            false,
            "D <= A while C > 0"
        )
    }
    val division = affineMap.constant.divideAndRemainder(fixedPointDivisor)
    if (division[1] != BigInteger.ZERO) {
        return FamilyCycleAudit(
            states,
            affineMap,
            "CONTRACTING_NONINTEGRAL_FIXED_POINT",
            null,
            null,
            false,
            "(D-A) does not divide C"
        )
    }
    val candidateQ = division[0]
    val candidateSource = BigInteger.ONE.shiftLeft(states.first().trailingOnes)
        .multiply(candidateQ).subtract(BigInteger.ONE)
    if (candidateQ.signum() <= 0 || !candidateQ.testBit(0)) {
        return FamilyCycleAudit(
            states,
            affineMap,
            "INVALID_FIXED_COFACTOR",
            candidateQ,
            candidateSource,
            false,
            "candidate q is not positive odd"
        )
    }

    var currentQ = candidateQ
    var failure = ""
    states.indices.forEach { index ->
        if (failure.isNotEmpty()) return@forEach
        val state = states[index]
        val expectedNext = states[(index + 1) % states.size]
        val numerator = BigInteger.valueOf(3).pow(state.trailingOnes)
            .multiply(currentQ).subtract(BigInteger.ONE)
        if (numerator.signum() <= 0 || numerator.lowestSetBit != state.terminalValuation) {
            failure = "terminal valuation mismatch at state $state"
            return@forEach
        }
        val blockDestination = numerator.shiftRight(state.terminalValuation)
        val destinationPlusOne = blockDestination.add(BigInteger.ONE)
        val actualNextTrailingOnes = destinationPlusOne.lowestSetBit
        if (actualNextTrailingOnes != expectedNext.trailingOnes) {
            failure = "next trailing-one count mismatch after state $state"
            return@forEach
        }
        currentQ = destinationPlusOne.shiftRight(actualNextTrailingOnes)
    }
    if (failure.isEmpty() && currentQ != candidateQ) {
        failure = "composed candidate did not return to q"
    }
    val exact = failure.isEmpty()
    val status = when {
        !exact -> "SPURIOUS_ABSTRACT_CANDIDATE"
        candidateSource == BigInteger.ONE -> "TRIVIAL_ONE_CYCLE"
        else -> "EXACT_NONTRIVIAL_CYCLE"
    }
    return FamilyCycleAudit(
        states,
        affineMap,
        status,
        candidateQ,
        candidateSource,
        exact,
        failure.ifEmpty { "exact family-state cycle" }
    )
}

fun enumerateObservedFamilyCycles(
    observations: List<TrailingOneFamilyTransitionObservation>,
    maximumCycleLength: Int = 3
): List<FamilyCycleAudit> {
    require(maximumCycleLength > 0)
    val adjacency = observations.asSequence()
        .filter { it.destinationTerminalValuation != null }
        .map {
            FamilyParameterState(it.sourceTrailingOnes, it.terminalValuation) to
                FamilyParameterState(it.destinationTrailingOnes, it.destinationTerminalValuation!!)
        }
        .distinct()
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, destinations) -> destinations.distinct().sorted() }
    val cycles = linkedMapOf<String, List<FamilyParameterState>>()

    fun visit(
        start: FamilyParameterState,
        current: FamilyParameterState,
        path: MutableList<FamilyParameterState>,
        visited: MutableSet<FamilyParameterState>
    ) {
        adjacency[current].orEmpty().forEach { next ->
            if (next == start) {
                val key = canonicalFamilyCycleKey(path)
                cycles.putIfAbsent(key, path.toList())
            } else if (path.size < maximumCycleLength && visited.add(next)) {
                path += next
                visit(start, next, path, visited)
                path.removeAt(path.lastIndex)
                visited.remove(next)
            }
        }
    }

    adjacency.keys.sorted().forEach { start ->
        visit(start, start, mutableListOf(start), mutableSetOf(start))
    }
    return cycles.values.map(::auditFamilyCycle)
        .sortedWith(compareBy<FamilyCycleAudit> { it.states.size }.thenBy { canonicalFamilyCycleKey(it.states) })
}

fun buildTrailingOneBlockPathRecord(
    seed: ULong,
    maximumBlocks: Int = DEFAULT_MAX_STEPS
): TrailingOneBlockPathRecord {
    require(seed > 1UL && seed and 1UL == 1UL)
    require(maximumBlocks > 0)
    val observations = mutableListOf<TrailingOneFamilyTransitionObservation>()
    var current = seed
    var peak = seed
    while (current >= seed && observations.size < maximumBlocks) {
        val observation = observeTrailingOneFamilyTransition(current)
        observations += observation
        current = observation.destination
        peak = maxOf(peak, current)
    }
    check(current < seed) { "No lower block boundary found for $seed within $maximumBlocks blocks." }
    val states = observations.map { it.sourceTrailingOnes to it.terminalValuation }
    var repeatedRun = 0
    var maximumRepeatedRun = 0
    var previousState: Pair<Int, Int>? = null
    states.forEach { state ->
        repeatedRun = if (state == previousState) repeatedRun + 1 else 1
        maximumRepeatedRun = maxOf(maximumRepeatedRun, repeatedRun)
        previousState = state
    }
    var minimumBoundSlack: Int? = null
    var runStart = 0
    while (runStart < observations.size) {
        var runEnd = runStart + 1
        val state = states[runStart]
        while (runEnd < observations.size && states[runEnd] == state) runEnd++
        val blockClass = trailingOneBlockClass(state.first, state.second)
        if (!blockClass.asymptoticallyContracting) {
            val bound = repeatedFamilyStateEscapeBound(
                state.first,
                state.second,
                observations[runStart].sourceQ.toString().toBigInteger()
            )
            val additionalRepeats = runEnd - runStart - 1
            val slack = bound.maximumAdditionalConsecutiveRepeats - additionalRepeats
            check(slack >= 0) { "Repeated-state divisibility bound failed for seed $seed at $state." }
            minimumBoundSlack = minimumBoundSlack?.let { minOf(it, slack) } ?: slack
        }
        runStart = runEnd
    }

    return TrailingOneBlockPathRecord(
        seed = seed,
        lowerOddValue = current,
        blocksToLower = observations.size,
        oddStepsToLower = observations.sumOf { it.sourceTrailingOnes },
        peakBlockBoundaryValue = peak,
        maximumCancellationDebt = observations.maxOf { it.sourceCancellationDebt },
        maximumConsecutiveRepeatedParameterState = maximumRepeatedRun,
        minimumRepeatedStateBoundSlack = minimumBoundSlack,
        parameterStates = states,
        cancellationDebts = observations.map { it.sourceCancellationDebt }
    )
}

fun buildInductiveDescentCertificate(
    seed: ULong,
    maxOddSteps: Int = DEFAULT_MAX_STEPS
): InductiveDescentCertificate {
    require(seed > 1UL && seed and 1UL == 1UL) { "Descent certificates require an odd seed above one." }
    require(maxOddSteps > 0)
    val steps = mutableListOf<AcceleratedOddStep>()
    var current = seed
    while (current >= seed && steps.size < maxOddSteps) {
        val step = acceleratedOddStep(current)
        steps += step
        current = step.destinationOdd
    }
    check(current < seed) { "No lower odd value found for $seed within $maxOddSteps odd steps." }
    val wordClass = cancellationWordClass(steps.map { it.trailingZeros })
    check(seed.toString().toBigInteger().mod(wordClass.modulus) == wordClass.sourceResidue) {
        "Seed $seed does not match its descent-word residue class."
    }
    check(wordClass.minimumSourceForDescent != null) {
        "The descent word for $seed is not asymptotically contracting."
    }
    check(seed.toString().toBigInteger() >= wordClass.minimumSourceForDescent) {
        "Seed $seed falls below its descent-word threshold."
    }
    return InductiveDescentCertificate(seed, steps, current, wordClass)
}

/**
 * Builds an adaptive binary partition of all odd suffixes. A node is certified
 * only when its width contains the complete 2^(K+1) source suffix of a checked
 * contracting descent word. Otherwise it is split by the next higher bit, or
 * left OPEN at [maximumWidth].
 *
 * This is a bounded coverage search, not a Collatz proof. OPEN leaves are an
 * explicit frontier and must never be interpreted as covered.
 */
fun buildResidueCoverageTree(
    maximumWidth: Int = DEFAULT_BIT_WIDTH,
    maxOddSteps: Int = DEFAULT_MAX_STEPS
): ResidueCoverageTree {
    require(maximumWidth in 1..61) { "Coverage width must be between 1 and 61." }
    require(maxOddSteps > 0)
    val nodes = mutableListOf<ResidueCoverageNode>()

    fun visit(width: Int, residue: ULong, parentId: String?, branchBit: Int?) {
        val modulus = 1UL shl width
        require(residue < modulus && residue and 1UL == 1UL)
        val isAllOnesBranch = residue == modulus - 1UL
        val id = "w${width}_r$residue"
        val representative = if (residue == 1UL) residue + modulus else residue
        var failureReason: String? = null
        val certificate = try {
            buildInductiveDescentCertificate(representative, maxOddSteps)
        } catch (exception: IllegalStateException) {
            failureReason = exception.message ?: exception::class.simpleName ?: "certificate failure"
            null
        }
        val wordClass = certificate?.cancellationWordClass
        val certificateWidth = wordClass?.totalShifts?.plus(1)
        val certifiesNode = wordClass != null &&
            certificateWidth!! <= width &&
            representative.toString().toBigInteger().mod(wordClass.modulus) == wordClass.sourceResidue &&
            wordClass.asymptoticallyContracting &&
            certificate.lowerOddValue < representative
        check(!isAllOnesBranch || !certifiesNode) {
            "The all-ones 2-adic -1 branch cannot have a finite contracting prefix at width $width."
        }
        val status = when {
            certifiesNode -> ResidueCoverageStatus.CERTIFIED
            width < maximumWidth -> ResidueCoverageStatus.SPLIT
            else -> ResidueCoverageStatus.OPEN
        }
        val reason = when (status) {
            ResidueCoverageStatus.CERTIFIED ->
                "exact word covers this suffix and every upward lift descends"
            ResidueCoverageStatus.SPLIT -> when {
                isAllOnesBranch ->
                    "persistent 2-adic -1 branch: forced [1,...,1] prefix is noncontracting"
                wordClass == null -> "representative has no bounded descent certificate; refine by one bit"
                else -> "certificate needs $certificateWidth suffix bits; refine by one bit"
            }
            ResidueCoverageStatus.OPEN -> when {
                isAllOnesBranch ->
                    "depth limit on persistent 2-adic -1 branch; finite refinement cannot close it"
                wordClass == null -> failureReason ?: "no bounded descent certificate"
                else -> "depth limit reached before the $certificateWidth-bit certificate class"
            }
        }
        val shiftDivisor = wordClass?.let { BigInteger.ONE.shiftLeft(it.totalShifts) }
        nodes += ResidueCoverageNode(
            id = id,
            parentId = parentId,
            branchBit = branchBit,
            width = width,
            residue = residue,
            modulus = modulus,
            suffixBinary = residue.toString(2).padStart(width, '0'),
            twoAdicLimit = if (isAllOnesBranch) "-1" else null,
            status = status,
            representativeSeed = representative,
            solvedOneException = residue == 1UL,
            lowerOddValue = certificate?.lowerOddValue,
            certificateSteps = certificate?.steps.orEmpty(),
            cancellationWord = wordClass?.cancellationWord.orEmpty(),
            certificateWidth = certificateWidth,
            certificateResidue = wordClass?.sourceResidue,
            certificateModulus = wordClass?.modulus,
            contractionMargin = wordClass?.let { shiftDivisor!!.subtract(it.affineMultiplier) },
            reason = reason
        )
        if (status == ResidueCoverageStatus.SPLIT) {
            visit(width + 1, residue, id, 0)
            visit(width + 1, residue + modulus, id, 1)
        }
    }

    visit(width = 1, residue = 1UL, parentId = null, branchBit = null)
    val certifiedOddSlots = nodes.asSequence()
        .filter { it.status == ResidueCoverageStatus.CERTIFIED }
        .map { BigInteger.ONE.shiftLeft(maximumWidth - it.width) }
        .fold(BigInteger.ZERO, BigInteger::add)
    val openOddSlots = nodes.asSequence()
        .filter { it.status == ResidueCoverageStatus.OPEN }
        .map { BigInteger.ONE.shiftLeft(maximumWidth - it.width) }
        .fold(BigInteger.ZERO, BigInteger::add)
    val totalOddSlots = BigInteger.ONE.shiftLeft(maximumWidth - 1)
    check(certifiedOddSlots.add(openOddSlots) == totalOddSlots) {
        "Coverage leaves do not partition all odd suffixes at width $maximumWidth."
    }
    return ResidueCoverageTree(
        maximumWidth = maximumWidth,
        nodes = nodes,
        certifiedOddSlots = certifiedOddSlots,
        openOddSlots = openOddSlots,
        totalOddSlots = totalOddSlots
    )
}

fun residueCoverageTreeDot(tree: ResidueCoverageTree): String = buildString {
    appendLine("digraph collatz_residue_coverage {")
    appendLine("  rankdir=TB;")
    appendLine("  graph [fontname=\"Consolas\", labelloc=\"t\", label=\"Odd Collatz residue coverage through ${tree.maximumWidth} bits\"];")
    appendLine("  node [shape=box, fontname=\"Consolas\", style=\"rounded,filled\"];")
    appendLine("  edge [fontname=\"Consolas\"];")
    tree.nodes.forEach { node ->
        val fill = when (node.status) {
            ResidueCoverageStatus.CERTIFIED -> "#B7E4C7"
            ResidueCoverageStatus.SPLIT -> if (node.twoAdicLimit == "-1") "#D9C2F0" else "#DDEBF7"
            ResidueCoverageStatus.OPEN -> if (node.twoAdicLimit == "-1") "#9D4EDD" else "#F4ACB7"
        }
        val detail = when (node.status) {
            ResidueCoverageStatus.CERTIFIED ->
                "word=${node.cancellationWord.joinToString(",")}\\n${node.representativeSeed}→${node.lowerOddValue}"
            ResidueCoverageStatus.SPLIT -> if (node.twoAdicLimit == "-1") {
                "2-adic limit -1\\nforced k=1 prefix"
            } else {
                "needs ${node.certificateWidth ?: "?"} bits"
            }
            ResidueCoverageStatus.OPEN -> if (node.twoAdicLimit == "-1") {
                "OPEN: 2-adic -1\\nfinite tree obstruction"
            } else {
                "OPEN\\nneeds ${node.certificateWidth ?: "?"} bits"
            }
        }
        appendLine("  \"${node.id}\" [fillcolor=\"$fill\", label=\"${node.suffixBinary}\\nw=${node.width}, r=${node.residue}\\n$detail\"];")
        if (node.parentId != null) {
            appendLine("  \"${node.parentId}\" -> \"${node.id}\" [label=\"${node.branchBit}\"];")
        }
    }
    appendLine("}")
}

private fun ResidueCoverageNode.leanCertificateName(): String = "certificate_$id"

private fun coverageChildren(
    tree: ResidueCoverageTree,
    node: ResidueCoverageNode
): List<ResidueCoverageNode> = tree.nodes
    .filter { it.parentId == node.id }
    .sortedBy { it.branchBit }
    .also { children ->
        if (node.status == ResidueCoverageStatus.SPLIT) {
            check(children.map { it.branchBit } == listOf(0, 1)) {
                "Split node ${node.id} does not have exact zero/one children."
            }
        } else {
            check(children.isEmpty()) { "Leaf ${node.id} unexpectedly has children." }
        }
    }

private fun coverageTreeLeanShape(
    tree: ResidueCoverageTree,
    node: ResidueCoverageNode,
    indent: String = "  "
): String = when (node.status) {
    ResidueCoverageStatus.CERTIFIED -> ".certified"
    ResidueCoverageStatus.OPEN -> ".unresolved"
    ResidueCoverageStatus.SPLIT -> {
        val children = coverageChildren(tree, node)
        buildString {
            appendLine(".split")
            append(indent).append("(")
                .append(coverageTreeLeanShape(tree, children[0], "$indent  "))
                .appendLine(")")
            append(indent).append("(")
                .append(coverageTreeLeanShape(tree, children[1], "$indent  "))
                .append(")")
        }
    }
}

private fun coverageTreeLeanSoundTerm(
    tree: ResidueCoverageTree,
    node: ResidueCoverageNode,
    indent: String = "  "
): String = when (node.status) {
    ResidueCoverageStatus.CERTIFIED -> "${node.leanCertificateName()}_sound"
    ResidueCoverageStatus.OPEN -> "True.intro"
    ResidueCoverageStatus.SPLIT -> {
        val children = coverageChildren(tree, node)
        buildString {
            appendLine("⟨")
            append(indent).append(coverageTreeLeanSoundTerm(tree, children[0], "$indent  "))
                .appendLine(",")
            append(indent).append(coverageTreeLeanSoundTerm(tree, children[1], "$indent  "))
                .append("⟩")
        }
    }
}

/**
 * Emits a standalone Lean source artifact. Numeric trajectories are rebuilt as
 * `RealizesWord` proofs, not trusted as pre-proved facts. A global odd-coverage
 * theorem is emitted only when the generated tree has no OPEN leaves.
 */
fun residueCoverageTreeLean(tree: ResidueCoverageTree): String {
    val root = tree.nodes.single { it.parentId == null }
    check(root.width == 1 && root.residue == 1UL) { "Coverage Lean export requires the odd root class." }
    return buildString {
        appendLine("import Collatz.RawCollatz")
        appendLine()
        appendLine("namespace Collatz.GeneratedCoverage")
        appendLine()
        appendLine("/- Generated certificate data. Lean rechecks every arithmetic step. -/")
        tree.nodes.filter { it.status == ResidueCoverageStatus.CERTIFIED }.forEach { node ->
            val certificateName = node.leanCertificateName()
            check(node.certificateSteps.isNotEmpty()) { "Certified node ${node.id} has no exact steps." }
            check(node.certificateSteps.first().source == node.representativeSeed)
            check(node.certificateSteps.last().destinationOdd == node.lowerOddValue)
            check(node.certificateSteps.map { it.trailingZeros } == node.cancellationWord)
            appendLine("theorem ${certificateName}_realizes :")
            appendLine(
                "    RealizesWord [${node.cancellationWord.joinToString(", ")}] " +
                    "${node.representativeSeed} ${node.lowerOddValue} := by"
            )
            node.certificateSteps.forEach { step ->
                appendLine("  refine ⟨${step.destinationOdd}, ?_, ?_⟩")
                appendLine("  · exact ⟨by norm_num [Odd], by norm_num, by norm_num [Odd]⟩")
            }
            appendLine("  exact ⟨rfl, by norm_num [Odd]⟩")
            appendLine()
            appendLine("theorem ${certificateName}_sound :")
            appendLine(
                "    CoverageTree.LeavesSound SolvedOrHasExactDescent " +
                    ".certified ${node.width} ${node.residue} := by"
            )
            if (node.solvedOneException) {
                appendLine("  exact residueOneCertificate_covers_leaf")
            } else {
                appendLine("  exact certifiedLeaf_sound_or_base_of_exactCertificate")
            }
            appendLine("    ${certificateName}_realizes")
            appendLine("    (by norm_num)")
            appendLine("    (by norm_num [wordData])")
            appendLine("    (by norm_num [wordData])")
            appendLine()
        }
        appendLine("def generatedCoverageTree : CoverageTree :=")
        append("  ").appendLine(coverageTreeLeanShape(tree, root, "    "))
        appendLine()
        appendLine("theorem generatedCoverageLeavesSound :")
        appendLine("    generatedCoverageTree.LeavesSound SolvedOrHasExactDescent 1 1 := by")
        appendLine("  dsimp only [generatedCoverageTree, CoverageTree.LeavesSound]")
        append("  exact ").appendLine(coverageTreeLeanSoundTerm(tree, root, "    "))
        appendLine()
        if (tree.openLeaves == 0) {
            appendLine("theorem generatedCoverageComplete : generatedCoverageTree.Complete := by")
            appendLine("  simp [generatedCoverageTree, CoverageTree.Complete]")
            appendLine()
            appendLine("theorem generatedOddClassSolvedOrDescends")
            appendLine("    (value : ℕ) (hodd : InResidueClass 1 1 value) :")
            appendLine("    SolvedOrHasExactDescent value :=")
            appendLine("  generatedCoverageTree.proves_root")
            appendLine("    generatedCoverageComplete generatedCoverageLeavesSound hodd")
            appendLine()
            appendLine("theorem generatedEveryOddReachesOne :")
            appendLine("    ∀ source, Odd source → ReachesOne source :=")
            appendLine("  completeCoverage_implies_odd_reachesOne")
            appendLine("    generatedCoverageTree generatedCoverageComplete generatedCoverageLeavesSound")
            appendLine()
            appendLine("theorem generatedEveryPositiveRawCollatzReachesOne :")
            appendLine("    ∀ source, 0 < source → RawCollatzReaches source 1 :=")
            appendLine("  completeCoverage_implies_all_positive_rawCollatzReachesOne")
            appendLine("    generatedCoverageTree generatedCoverageComplete generatedCoverageLeavesSound")
        } else {
            appendLine("theorem generatedCoverageIncomplete : ¬generatedCoverageTree.Complete := by")
            appendLine("  simp [generatedCoverageTree, CoverageTree.Complete]")
            appendLine()
            appendLine("-- No root coverage theorem is emitted while unresolved leaves remain.")
        }
        appendLine()
        appendLine("end Collatz.GeneratedCoverage")
    }
}

fun buildLaunchRecord(seed: ULong, maxOddSteps: Int = DEFAULT_MAX_STEPS): LaunchRecord {
    val descentCertificate = buildInductiveDescentCertificate(seed, maxOddSteps)
    var current = seed
    var totalOddSteps = 0
    var totalRawSteps = 0
    var peakRaw = seed
    var peakOdd = seed
    while (current != 1UL && totalOddSteps < maxOddSteps) {
        val step = acceleratedOddStep(current)
        peakRaw = maxOf(peakRaw, step.rawThreeNPlusOne)
        peakOdd = maxOf(peakOdd, step.destinationOdd)
        totalRawSteps += 1 + step.trailingZeros
        totalOddSteps++
        current = step.destinationOdd
    }
    check(current == 1UL) { "Seed $seed did not reach one within $maxOddSteps odd steps." }

    val stepsToLower = descentCertificate.steps
    val wordClass = descentCertificate.cancellationWordClass
    val rawStepsToLower = stepsToLower.sumOf { 1 + it.trailingZeros }
    val peakBeforeLower = stepsToLower.maxOf { it.rawThreeNPlusOne }
    val prefixClasses = stepsToLower.indices.map { index ->
        cancellationWordClass(stepsToLower.take(index + 1).map { it.trailingZeros })
    }
    val maximumPressureClass = prefixClasses.maxBy { it.multiplicativeLog2Growth }
    val firstContractingPrefix = prefixClasses.indexOfFirst { it.asymptoticallyContracting } + 1
    return LaunchRecord(
        seed = seed,
        seedBinary = seed.toString(2),
        lowerOddValue = descentCertificate.lowerOddValue,
        oddStepsToLower = stepsToLower.size,
        rawStepsThroughLowerOdd = rawStepsToLower,
        cancellationWordToLower = stepsToLower.map { it.trailingZeros },
        descentClassModulus = wordClass.modulus,
        descentClassResidue = wordClass.sourceResidue,
        descentThreshold = wordClass.minimumSourceForDescent!!,
        peakRawBeforeLower = peakBeforeLower,
        intrinsicPeakToSeedRatio = peakBeforeLower.toDouble() / seed.toDouble(),
        maximumCancellationDebt = prefixClasses.maxOf { it.cancellationDebt },
        maximumMultiplicativeLog2Growth = maximumPressureClass.multiplicativeLog2Growth,
        maximumPressurePrefix = maximumPressureClass.cancellationWord,
        maximumPressureSourceSuffixBinary = maximumPressureClass.sourceSuffixBinary,
        firstContractingPrefixOddSteps = firstContractingPrefix,
        contractingPrefixToLowerGap = stepsToLower.size - firstContractingPrefix,
        inheritedRawStepsToOne = totalRawSteps - rawStepsToLower,
        totalOddStepsToOne = totalOddSteps,
        totalRawStepsToOne = totalRawSteps,
        peakRawValue = peakRaw,
        peakOddValue = peakOdd,
        peakBitGrowth = bitLength(peakRaw) - bitLength(seed),
        peakToSeedRatio = peakRaw.toDouble() / seed.toDouble()
    )
}

fun collectLaunchRecords(maxSeed: ULong = (1UL shl DEFAULT_LAUNCH_WIDTH) - 1UL): List<LaunchRecord> {
    require(maxSeed >= 3UL)
    var longestPath = -1
    var highestPeak = 0UL
    var highestRelativeExcursion = -1.0
    var longestDescentDelay = -1
    var highestIntrinsicExcursion = -1.0
    return (3UL..maxSeed step 2).map { seed ->
        val record = buildLaunchRecord(seed)
        val pathRecord = record.totalRawStepsToOne > longestPath
        val peakRecord = record.peakRawValue > highestPeak
        val relativeRecord = record.peakToSeedRatio > highestRelativeExcursion
        val descentDelayRecord = record.oddStepsToLower > longestDescentDelay
        val intrinsicRecord = record.intrinsicPeakToSeedRatio > highestIntrinsicExcursion
        longestPath = maxOf(longestPath, record.totalRawStepsToOne)
        highestPeak = maxOf(highestPeak, record.peakRawValue)
        highestRelativeExcursion = maxOf(highestRelativeExcursion, record.peakToSeedRatio)
        longestDescentDelay = maxOf(longestDescentDelay, record.oddStepsToLower)
        highestIntrinsicExcursion = maxOf(highestIntrinsicExcursion, record.intrinsicPeakToSeedRatio)
        record.copy(
            isTotalPathRecord = pathRecord,
            isPeakValueRecord = peakRecord,
            isRelativeExcursionRecord = relativeRecord,
            isDescentDelayRecord = descentDelayRecord,
            isIntrinsicExcursionRecord = intrinsicRecord
        )
    }
}

fun summarizeLaunchPrefixes(
    records: List<LaunchRecord>,
    prefixLength: Int = 8
): List<LaunchPrefixSummary> {
    require(prefixLength > 0)
    return records.groupBy { it.cancellationWordToLower.take(prefixLength) }
        .map { (prefix, matching) ->
            val prefixClass = cancellationWordClass(prefix)
            val slowestDescent = matching.maxBy { it.oddStepsToLower }
            val highestPeak = matching.maxBy { it.peakRawBeforeLower }
            val highestRelative = matching.maxBy { it.intrinsicPeakToSeedRatio }
            val highestDebt = matching.maxBy { it.maximumCancellationDebt }
            val highestPressure = matching.maxBy { it.maximumMultiplicativeLog2Growth }
            LaunchPrefixSummary(
                cancellationPrefix = prefix,
                count = matching.size,
                sourceSuffixBinary = prefixClass.sourceSuffixBinary,
                maximumOddStepsToLower = slowestDescent.oddStepsToLower,
                slowestDescentSeed = slowestDescent.seed,
                maximumIntrinsicPeak = highestPeak.peakRawBeforeLower,
                highestIntrinsicPeakSeed = highestPeak.seed,
                maximumIntrinsicPeakToSeedRatio = highestRelative.intrinsicPeakToSeedRatio,
                highestIntrinsicExcursionSeed = highestRelative.seed,
                maximumCancellationDebt = highestDebt.maximumCancellationDebt,
                highestDebtSeed = highestDebt.seed,
                maximumMultiplicativeLog2Growth = highestPressure.maximumMultiplicativeLog2Growth,
                highestPressureSeed = highestPressure.seed
            )
        }
        .sortedWith(
            compareByDescending<LaunchPrefixSummary> { it.maximumOddStepsToLower }
                .thenByDescending { it.maximumIntrinsicPeakToSeedRatio }
        )
}

fun summarizeLaunchConditions(records: List<LaunchRecord>): List<LaunchConditionSummary> =
    records.groupBy { it.cancellationWordToLower }
        .map { (word, matching) ->
            val wordClass = cancellationWordClass(word)
            val longestPath = matching.maxBy { it.totalRawStepsToOne }
            val highestPeak = matching.maxBy { it.peakRawValue }
            val highestRelativeExcursion = matching.maxBy { it.peakToSeedRatio }
            LaunchConditionSummary(
                cancellationWord = word,
                count = matching.size,
                sourceSuffixBinary = wordClass.sourceSuffixBinary,
                descentThreshold = wordClass.minimumSourceForDescent!!,
                maximumRawStepsToOne = longestPath.totalRawStepsToOne,
                longestPathSeed = longestPath.seed,
                maximumPeakValue = highestPeak.peakRawValue,
                highestPeakSeed = highestPeak.seed,
                maximumPeakToSeedRatio = highestRelativeExcursion.peakToSeedRatio,
                highestRelativeExcursionSeed = highestRelativeExcursion.seed
            )
        }
        .sortedWith(
            compareByDescending<LaunchConditionSummary> { it.maximumRawStepsToOne }
                .thenByDescending { it.maximumPeakValue }
        )

/**
 * Counts same-offset 4-bit window transitions over the requested seed families.
 * Only windows intersecting the source value's active bit range are sampled;
 * [BitPatternTransition.offset] keeps position-dependent behavior visible.
 */
fun collectBitPatternTransitions(
    seeds: List<BitPatternSeed>,
    width: Int = DEFAULT_BIT_WIDTH,
    maxSteps: Int = DEFAULT_MAX_STEPS
): List<BitPatternTransition> {
    require(width in 4..64 && width % 4 == 0) { "Width must be a positive multiple of four up to 64." }
    require(maxSteps > 0) { "Maximum step count must be positive." }

    val counts = mutableMapOf<TransitionKey, Int>()
    seeds.forEach { seed ->
        var value = seed.value
        var steps = 0
        while (value != 1UL && steps < maxSteps) {
            val next = nextValue(value)
            val move = moveType(value)
            val highestActiveOffset = minOf(width - 4, maxOf(0, bitLength(value) - 4))
            for (offset in 0..highestActiveOffset) {
                val from = bitWindowState(value, offset).pattern
                val to = bitWindowState(next, offset).pattern
                val key = TransitionKey(seed.family, offset, from, to, move)
                counts[key] = (counts[key] ?: 0) + 1
            }
            value = next
            steps++
        }
    }

    return counts.entries
        .map { (key, count) ->
            BitPatternTransition(
                family = key.family,
                offset = key.offset,
                moveType = key.moveType,
                fromPattern = key.fromPattern,
                toPattern = key.toPattern,
                count = count
            )
        }
        .sortedWith(compareByDescending<BitPatternTransition> { it.count }
            .thenBy { it.family }
            .thenBy { it.offset }
            .thenBy { it.fromPattern }
            .thenBy { it.toPattern })
}

fun writeBitPatternAnalysis(
    outputDirectory: File = File(System.getProperty("collatz.bitPattern.output") ?: DEFAULT_BIT_PATTERN_OUTPUT),
    width: Int = System.getProperty("collatz.bitPattern.width")?.toInt() ?: DEFAULT_BIT_WIDTH,
    maxSteps: Int = System.getProperty("collatz.bitPattern.maxSteps")?.toInt() ?: DEFAULT_MAX_STEPS
) {
    outputDirectory.mkdirs()
    val seeds = repeatedNibbleSeeds(width) + slidingNibbleSeeds(width)
    outputDirectory.resolve("seeds.csv").writeText(
        buildString {
            appendLine("family,patternHex,position,value")
            seeds.forEach { appendLine("${it.family},${it.pattern.toString(16)},${it.position},${it.value}") }
        }
    )
    outputDirectory.resolve("pattern-states.csv").writeText(
        buildString {
            appendLine("patternHex,oneBits,zeroBits,adjacentOnePairs,longestOneRun,trailingZeros,leadingZeros,spreadScore")
            (0..15).forEach {
                val state = bitWindowState(it.toULong(), 0)
                appendLine("${state.patternHex},${state.oneBits},${state.zeroBits},${state.adjacentOnePairs},${state.longestOneRun},${state.trailingZeros},${state.leadingZeros},${state.spreadScore}")
            }
        }
    )
    outputDirectory.resolve("transitions.csv").writeText(
        buildString {
            appendLine("family,offset,fromPatternHex,toPatternHex,moveType,count")
            collectBitPatternTransitions(seeds, width, maxSteps).forEach {
                appendLine("${it.family},${it.offset},${it.fromPattern.toString(16)},${it.toPattern.toString(16)},${it.moveType},${it.count}")
            }
        }
    )
    outputDirectory.resolve("odd-residue-classes.csv").writeText(
        buildString {
            appendLine("sourceResidueMod16,rawThreeNPlusOneResidueMod16,minimumTrailingZeros,trailingZerosAreExact,guaranteesAcceleratedDescent")
            oddResidueClasses().forEach {
                appendLine("${it.sourceResidueMod16},${it.rawResidueMod16},${it.minimumTrailingZeros},${it.trailingZerosAreExact},${it.guaranteesAcceleratedDescent}")
            }
        }
    )
    val oddObservations = collectAcceleratedOddObservations(seeds, maxSteps)
    outputDirectory.resolve("accelerated-odd-steps.csv").writeText(
        buildString {
            appendLine("family,seedPatternHex,seedPosition,seedValue,oddStepIndex,source,sourceTrailingOnes,predictedSingleShiftRunLength,sourceResidueMod16,selfAddedThreeN,threeNTrailingOnes,rawThreeNPlusOne,trailingZeros,destinationOdd,destinationResidueMod16,decreases,sourceBitLength,destinationBitLength,hammingWeightDelta,consecutiveSingleShiftSteps")
            oddObservations.forEach { observation ->
                val step = observation.step
                appendLine(
                    "${observation.seed.family},${observation.seed.pattern.toString(16)},${observation.seed.position},${observation.seed.value}," +
                        "${observation.oddStepIndex},${step.source},${step.sourceTrailingOnes},${step.predictedSingleShiftRunLength}," +
                        "${step.sourceResidueMod16},${step.selfAddedThreeN},${step.threeNTrailingOnes}," +
                        "${step.rawThreeNPlusOne}," +
                        "${step.trailingZeros},${step.destinationOdd},${step.destinationResidueMod16},${step.decreases}," +
                        "${step.sourceBitLength},${step.destinationBitLength},${step.hammingWeightDelta}," +
                        observation.consecutiveSingleShiftSteps
                )
            }
        }
    )
    val decompositions = oddObservations.asSequence()
        .map { it.step.source }
        .distinct()
        .sorted()
        .map(::decomposeThreeNPlusOne)
        .toList()
    outputDirectory.resolve("odd-bit-decomposition.csv").writeText(
        buildString {
            appendLine("source,sourceBinary,shiftedSource,shiftedSourceBinary,selfAddedThreeN,selfAddedThreeNBinary,threeNTrailingOnes,rawThreeNPlusOne,rawThreeNPlusOneBinary")
            decompositions.forEach {
                val width = bitLength(it.rawThreeNPlusOne)
                appendLine(
                    "${it.source},${it.source.toString(2).padStart(width, '0')}," +
                        "${it.shiftedSource},${it.shiftedSource.toString(2).padStart(width, '0')}," +
                        "${it.selfAddedThreeN},${it.selfAddedThreeN.toString(2).padStart(width, '0')}," +
                        "${it.threeNTrailingOnes},${it.rawThreeNPlusOne}," +
                        it.rawThreeNPlusOne.toString(2).padStart(width, '0')
                )
            }
        }
    )
    outputDirectory.resolve("self-add-carries.csv").writeText(
        buildString {
            appendLine("source,bitPosition,sourceBit,shiftedSourceBit,carryIn,outputBit,carryOut")
            decompositions.forEach { decomposition ->
                decomposition.selfAddBits.forEach { bit ->
                    appendLine(
                        "${decomposition.source},${bit.position},${bit.sourceBit},${bit.shiftedSourceBit}," +
                            "${bit.carryIn},${bit.outputBit},${bit.carryOut}"
                    )
                }
            }
        }
    )
    outputDirectory.resolve("self-add-state-machine.csv").writeText(
        buildString {
            appendLine("previousSourceBit,carryIn,sourceBit,outputBit,nextPreviousSourceBit,carryOut")
            selfAddStateTransitions().forEach {
                appendLine(
                    "${it.previousSourceBit},${it.carryIn},${it.sourceBit},${it.outputBit}," +
                        "${it.nextPreviousSourceBit},${it.carryOut}"
                )
            }
        }
    )
    outputDirectory.resolve("self-add-trailing-one-classes.csv").writeText(
        buildString {
            appendLine("trailingOnesInThreeN,modulus,sourceResidue,closedFormMultiplier,frequencyAmongOddInputs,sourceSuffixBinary,emittedThreeNSuffixBinary,selfAddStatePath")
            trailingOneEmissionClasses(minOf(width, 60)).forEach {
                appendLine(
                    "${it.trailingOnesInThreeN},${it.modulus},${it.sourceResidue},${it.closedFormMultiplier}," +
                        "${it.frequencyAmongOddInputs},${it.sourceSuffixBinary}," +
                        "${it.emittedThreeNSuffixBinary},\"${it.selfAddStatePath}\""
                )
            }
        }
    )
    outputDirectory.resolve("emission-class-transitions.csv").writeText(
        buildString {
            appendLine("currentTrailingOnes,currentParity,destinationConstant,nextTrailingOnes,quotientModulus,quotientResidue,quotientSuffixBinary,conditionalFrequency")
            emissionClassTransitions(minOf(width, 60), minOf(width, 60)).forEach {
                appendLine(
                    "${it.currentTrailingOnes},${it.currentParity},${it.destinationConstant}," +
                        "${it.nextTrailingOnes},${it.quotientModulus},${it.quotientResidue}," +
                        "${it.quotientSuffixBinary},${it.conditionalFrequency}"
                )
            }
        }
    )
    val observedCancellationWords = oddObservations
        .groupBy { it.seed }
        .values
        .flatMap { seedObservations ->
            val cancellations = seedObservations.sortedBy { it.oddStepIndex }.map { it.step.trailingZeros }
            (1..minOf(6, cancellations.size)).map { prefixLength -> cancellations.take(prefixLength) }
        }
        .filter { it.sum() <= 60 }
        .distinct()
        .sortedWith(compareBy<List<Int>> { it.size }.thenBy { it.joinToString(",") })
    outputDirectory.resolve("cancellation-word-classes.csv").writeText(
        buildString {
            appendLine("cancellationWord,oddStepCount,totalShifts,modulus,sourceResidue,sourceSuffixBinary,frequencyAmongOddInputs,affineMultiplier,affineConstant,asymptoticallyContracting,minimumTotalShiftsForContraction,cancellationDebt,multiplicativeLog2Growth,minimumSourceForDescent,exceptionalMemberCount,everyMemberOfClassDecreases,minimumNextCancellationForContraction")
            observedCancellationWords.map(::cancellationWordClass).forEach {
                appendLine(
                    "\"${it.cancellationWord.joinToString(",")}\",${it.oddStepCount},${it.totalShifts}," +
                        "${it.modulus},${it.sourceResidue},${it.sourceSuffixBinary},${it.frequencyAmongOddInputs}," +
                        "${it.affineMultiplier},${it.affineConstant},${it.asymptoticallyContracting}," +
                        "${it.minimumTotalShiftsForContraction},${it.cancellationDebt}," +
                        "${"%.6f".format(java.util.Locale.ROOT, it.multiplicativeLog2Growth)}," +
                        "${it.minimumSourceForDescent ?: ""},${it.exceptionalMemberCount ?: ""}," +
                        "${it.everyMemberOfClassDecreases},${it.minimumNextCancellationForContraction}"
                )
            }
        }
    )
    outputDirectory.resolve("contracting-word-exception-audit.csv").writeText(
        buildString {
            appendLine("cancellationWord,arithmeticExceptionCount,inspectedExceptionCount,auditComplete,hitOneBeforeWordCompletedCount,mismatchedCancellationCount,validNonDescendingCount,unexpectedDescendingCount")
            observedCancellationWords.asSequence()
                .map(::cancellationWordClass)
                .filter { it.asymptoticallyContracting && it.exceptionalMemberCount != BigInteger.ZERO }
                .map(::auditCancellationWordExceptions)
                .forEach {
                    appendLine(
                        "\"${it.cancellationWord.joinToString(",")}\",${it.arithmeticExceptionCount}," +
                            "${it.inspectedExceptionCount},${it.auditComplete},${it.hitOneBeforeWordCompletedCount}," +
                            "${it.mismatchedCancellationCount},${it.validNonDescendingCount}," +
                            it.unexpectedDescendingCount
                    )
                }
        }
    )
    outputDirectory.resolve("noncontracting-cancellation-frontier.csv").writeText(
        buildString {
            appendLine("cancellationWord,oddStepCount,totalShifts,sourceResidue,sourceSuffixBinary,affineMultiplier,shiftDivisor,cancellationDebt,multiplicativeLog2Growth,minimumNextCancellationForContraction")
            nonContractingCancellationWords().forEach {
                appendLine(
                    "\"${it.cancellationWord.joinToString(",")}\",${it.oddStepCount},${it.totalShifts}," +
                        "${it.sourceResidue},${it.sourceSuffixBinary},${it.affineMultiplier}," +
                        "${BigInteger.ONE.shiftLeft(it.totalShifts)},${it.cancellationDebt}," +
                        "${"%.6f".format(java.util.Locale.ROOT, it.multiplicativeLog2Growth)}," +
                        it.minimumNextCancellationForContraction
                )
            }
        }
    )
    outputDirectory.resolve("trailing-one-clump-resolution.csv").writeText(
        buildString {
            appendLine("source,trailingOnes,singleShiftSteps,valueAfterSingleShiftRun,terminatingTrailingZeros,requiredTerminatingTrailingZeros,destinationAfterResolution,blockDecreases,bitLengthDelta,hammingWeightDelta")
            oddObservations.asSequence()
                .map { it.step.source }
                .filter { it > 1UL }
                .distinct()
                .sorted()
                .map(::resolveTrailingOneClump)
                .forEach {
                    appendLine(
                        "${it.source},${it.trailingOnes},${it.singleShiftSteps},${it.valueAfterSingleShiftRun}," +
                            "${it.terminatingTrailingZeros},${it.requiredTerminatingTrailingZeros}," +
                            "${it.destinationAfterResolution},${it.blockDecreases}," +
                            "${it.bitLengthDelta},${it.hammingWeightDelta}"
                    )
                }
        }
    )
    outputDirectory.resolve("trailing-one-block-classes.csv").writeText(
        buildString {
            appendLine("trailingOnes,terminalValuation,oddStepCount,totalShifts,cancellationWord,qModulus,qResidue,sourceFormula,destinationFormula,contractionMargin,asymptoticallyContracting,minimumQForDescent,minimumTerminalValuationForContraction")
            for (trailingOnes in 1..width) {
                for (terminalValuation in 1..width) {
                    val block = trailingOneBlockClass(trailingOnes, terminalValuation)
                    appendLine(
                        "${block.trailingOnes},${block.terminalValuation},${block.oddStepCount}," +
                            "${block.totalShifts},\"${block.cancellationWord.joinToString(",")}\"," +
                            "${block.qModulus},${block.qResidue},\"${block.sourceMultiplier}*q-1\"," +
                            "\"(${block.destinationNumeratorMultiplier}*q-1)/${BigInteger.ONE.shiftLeft(block.terminalValuation)}\"," +
                            "${block.contractionMargin},${block.asymptoticallyContracting}," +
                            "${block.minimumQForDescent ?: ""},${block.minimumTerminalValuationForContraction}"
                    )
                }
            }
        }
    )
    outputDirectory.resolve("trailing-one-family-transition-classes.csv").writeText(
        buildString {
            appendLine("sourceTrailingOnes,terminalValuation,destinationTrailingOnes,qModulus,qResidue,destinationQResidue,destinationQStep,sourceQFormula,destinationQFormula")
            for (sourceTrailingOnes in 1..width) {
                for (terminalValuation in 1..width) {
                    for (destinationTrailingOnes in 1..width) {
                        val transition = trailingOneFamilyTransitionClass(
                            sourceTrailingOnes,
                            terminalValuation,
                            destinationTrailingOnes
                        )
                        appendLine(
                            "${transition.sourceTrailingOnes},${transition.terminalValuation}," +
                                "${transition.destinationTrailingOnes},${transition.qModulus}," +
                                "${transition.qResidue},${transition.destinationQResidue}," +
                                "${transition.destinationQStep},\"${transition.sourceQFormula}\"," +
                                "\"${transition.destinationQFormula}\""
                        )
                    }
                }
            }
        }
    )
    val defaultLaunchMaxSeed = (1UL shl minOf(width, DEFAULT_LAUNCH_WIDTH)) - 1UL
    val launchMaxSeed = System.getProperty("collatz.bitPattern.launchMaxSeed")?.toULong() ?: defaultLaunchMaxSeed
    val familyTransitionObservations = (3UL..launchMaxSeed step 2)
        .map(::observeTrailingOneFamilyTransition)
    outputDirectory.resolve("trailing-one-family-transition-observations.csv").writeText(
        buildString {
            appendLine("source,sourceTrailingOnes,terminalValuation,sourceQ,destination,destinationTrailingOnes,destinationQ,blockDecreases,bitLengthDelta,sourceQResidueMatches,sourceCancellationDebt,destinationTerminalValuation,destinationCancellationDebt")
            familyTransitionObservations.forEach { observation ->
                appendLine(
                    "${observation.source},${observation.sourceTrailingOnes}," +
                        "${observation.terminalValuation},${observation.sourceQ}," +
                        "${observation.destination},${observation.destinationTrailingOnes}," +
                        "${observation.destinationQ},${observation.blockDecreases}," +
                        "${observation.bitLengthDelta},${observation.sourceQResidueMatches}," +
                        "${observation.sourceCancellationDebt}," +
                        "${observation.destinationTerminalValuation ?: ""}," +
                        "${observation.destinationCancellationDebt ?: ""}"
                )
            }
        }
    )
    outputDirectory.resolve("trailing-one-family-transition-summary.csv").writeText(
        buildString {
            appendLine("sourceTrailingOnes,terminalValuation,destinationTrailingOnes,count,decreasingCount,nondecreasingCount,minimumSourceQ,maximumSourceQ,minimumDestinationQ,maximumDestinationQ,maximumBitLengthDelta,qModulus,qResidue,destinationQResidue,destinationQStep")
            familyTransitionObservations
                .groupBy { Triple(it.sourceTrailingOnes, it.terminalValuation, it.destinationTrailingOnes) }
                .toSortedMap(compareBy<Triple<Int, Int, Int>> { it.first }.thenBy { it.second }.thenBy { it.third })
                .forEach { (state, observations) ->
                    val transition = trailingOneFamilyTransitionClass(state.first, state.second, state.third)
                    appendLine(
                        "${state.first},${state.second},${state.third},${observations.size}," +
                            "${observations.count { it.blockDecreases }}," +
                            "${observations.count { !it.blockDecreases }}," +
                            "${observations.minOf { it.sourceQ }},${observations.maxOf { it.sourceQ }}," +
                            "${observations.minOf { it.destinationQ }},${observations.maxOf { it.destinationQ }}," +
                            "${observations.maxOf { it.bitLengthDelta }},${transition.qModulus}," +
                            "${transition.qResidue},${transition.destinationQResidue},${transition.destinationQStep}"
                    )
                }
        }
    )
    val maximumCycleLength = System.getProperty("collatz.bitPattern.familyCycleMaxLength")
        ?.toInt() ?: 3
    val maximumCycleSweepLength = System.getProperty("collatz.bitPattern.familyCycleSweepMaxLength")
        ?.toInt() ?: maxOf(maximumCycleLength, 4)
    val familyCycleSweepAudits = enumerateObservedFamilyCycles(
        familyTransitionObservations,
        maximumCycleSweepLength
    )
    val familyCycleAudits = familyCycleSweepAudits.filter { it.states.size <= maximumCycleLength }
    outputDirectory.resolve("trailing-one-family-cycle-audit.csv").writeText(
        buildString {
            appendLine("cycleLength,states,multiplier,constant,divisor,status,candidateQ,candidateSource,exactCycle,detail")
            familyCycleAudits.forEach { audit ->
                appendLine(
                    "${audit.states.size},\"${audit.states.joinToString(";")}\"," +
                        "${audit.affineMap.multiplier},${audit.affineMap.constant}," +
                        "${audit.affineMap.divisor},${audit.status}," +
                        "${audit.candidateQ ?: ""},${audit.candidateSource ?: ""}," +
                        "${audit.exactCycle},\"${audit.detail}\""
                )
            }
        }
    )
    outputDirectory.resolve("trailing-one-family-cycle-summary.csv").writeText(
        buildString {
            appendLine("maximumCycleLength,totalAbstractCycles,status,count")
            familyCycleAudits.groupingBy { it.status }.eachCount().toSortedMap()
                .forEach { (status, count) ->
                    appendLine("$maximumCycleLength,${familyCycleAudits.size},$status,$count")
                }
        }
    )
    outputDirectory.resolve("trailing-one-family-cycle-depth-summary.csv").writeText(
        buildString {
            appendLine("maximumCycleLength,totalAbstractCycles,status,count")
            for (cycleLength in 1..maximumCycleSweepLength) {
                val auditsThroughLength = familyCycleSweepAudits.filter { it.states.size <= cycleLength }
                auditsThroughLength.groupingBy { it.status }.eachCount().toSortedMap()
                    .forEach { (status, count) ->
                        appendLine("$cycleLength,${auditsThroughLength.size},$status,$count")
                    }
            }
        }
    )
    val blockPathRecords = (3UL..launchMaxSeed step 2)
        .map { buildTrailingOneBlockPathRecord(it, maxSteps) }
    outputDirectory.resolve("trailing-one-block-launch-paths.csv").writeText(
        buildString {
            appendLine("seed,lowerOddValue,blocksToLower,oddStepsToLower,peakBlockBoundaryValue,maximumCancellationDebt,maximumConsecutiveRepeatedParameterState,minimumRepeatedStateBoundSlack,parameterStates,cancellationDebts")
            blockPathRecords.forEach { record ->
                appendLine(
                    "${record.seed},${record.lowerOddValue},${record.blocksToLower}," +
                        "${record.oddStepsToLower},${record.peakBlockBoundaryValue}," +
                        "${record.maximumCancellationDebt}," +
                        "${record.maximumConsecutiveRepeatedParameterState}," +
                        "${record.minimumRepeatedStateBoundSlack ?: ""}," +
                        "\"${record.parameterStates.joinToString(";") { "${it.first}:${it.second}" }}\"," +
                        "\"${record.cancellationDebts.joinToString(",")}\""
                )
            }
        }
    )
    outputDirectory.resolve("trailing-one-block-launch-summary.csv").writeText(
        buildString {
            appendLine("blocksToLower,count,cumulativeCount,cumulativeFraction")
            var cumulative = 0
            blockPathRecords.groupingBy { it.blocksToLower }.eachCount().toSortedMap()
                .forEach { (blocks, count) ->
                    cumulative += count
                    appendLine(
                        "$blocks,$count,$cumulative," +
                            "${"%.8f".format(java.util.Locale.ROOT, cumulative.toDouble() / blockPathRecords.size)}"
                    )
                }
        }
    )
    val launchRecords = collectLaunchRecords(launchMaxSeed)
    outputDirectory.resolve("launch-records.csv").writeText(
        buildString {
            appendLine("seed,seedBinary,lowerOddValue,oddStepsToLower,rawStepsThroughLowerOdd,cancellationWordToLower,descentClassModulus,descentClassResidue,descentThreshold,peakRawBeforeLower,intrinsicPeakToSeedRatio,maximumCancellationDebt,maximumMultiplicativeLog2Growth,maximumPressurePrefix,maximumPressureSourceSuffixBinary,firstContractingPrefixOddSteps,contractingPrefixToLowerGap,inheritedRawStepsToOne,totalOddStepsToOne,totalRawStepsToOne,peakRawValue,peakOddValue,peakBitGrowth,peakToSeedRatio,isTotalPathRecord,isPeakValueRecord,isRelativeExcursionRecord,isDescentDelayRecord,isIntrinsicExcursionRecord")
            launchRecords.forEach {
                appendLine(
                    "${it.seed},${it.seedBinary},${it.lowerOddValue},${it.oddStepsToLower}," +
                        "${it.rawStepsThroughLowerOdd},\"${it.cancellationWordToLower.joinToString(",")}\"," +
                        "${it.descentClassModulus},${it.descentClassResidue},${it.descentThreshold}," +
                        "${it.peakRawBeforeLower},${"%.6f".format(java.util.Locale.ROOT, it.intrinsicPeakToSeedRatio)}," +
                        "${it.maximumCancellationDebt}," +
                        "${"%.6f".format(java.util.Locale.ROOT, it.maximumMultiplicativeLog2Growth)}," +
                        "\"${it.maximumPressurePrefix.joinToString(",")}\",${it.maximumPressureSourceSuffixBinary}," +
                        "${it.firstContractingPrefixOddSteps},${it.contractingPrefixToLowerGap},${it.inheritedRawStepsToOne}," +
                        "${it.totalOddStepsToOne},${it.totalRawStepsToOne},${it.peakRawValue},${it.peakOddValue}," +
                        "${it.peakBitGrowth},${"%.6f".format(java.util.Locale.ROOT, it.peakToSeedRatio)}," +
                        "${it.isTotalPathRecord},${it.isPeakValueRecord},${it.isRelativeExcursionRecord}," +
                        "${it.isDescentDelayRecord},${it.isIntrinsicExcursionRecord}"
                )
            }
        }
    )
    outputDirectory.resolve("launch-condition-summary.csv").writeText(
        buildString {
            appendLine("cancellationWordToLower,count,sourceSuffixBinary,descentThreshold,maximumRawStepsToOne,longestPathSeed,maximumPeakValue,highestPeakSeed,maximumPeakToSeedRatio,highestRelativeExcursionSeed")
            summarizeLaunchConditions(launchRecords).forEach {
                appendLine(
                    "\"${it.cancellationWord.joinToString(",")}\",${it.count},${it.sourceSuffixBinary}," +
                        "${it.descentThreshold},${it.maximumRawStepsToOne},${it.longestPathSeed}," +
                        "${it.maximumPeakValue},${it.highestPeakSeed}," +
                        "${"%.6f".format(java.util.Locale.ROOT, it.maximumPeakToSeedRatio)}," +
                        it.highestRelativeExcursionSeed
                )
            }
        }
    )
    outputDirectory.resolve("launch-prefix-summary.csv").writeText(
        buildString {
            appendLine("cancellationPrefix,count,sourceSuffixBinary,maximumOddStepsToLower,slowestDescentSeed,maximumIntrinsicPeak,highestIntrinsicPeakSeed,maximumIntrinsicPeakToSeedRatio,highestIntrinsicExcursionSeed,maximumCancellationDebt,highestDebtSeed,maximumMultiplicativeLog2Growth,highestPressureSeed")
            summarizeLaunchPrefixes(launchRecords).forEach {
                appendLine(
                    "\"${it.cancellationPrefix.joinToString(",")}\",${it.count},${it.sourceSuffixBinary}," +
                        "${it.maximumOddStepsToLower},${it.slowestDescentSeed},${it.maximumIntrinsicPeak}," +
                        "${it.highestIntrinsicPeakSeed}," +
                        "${"%.6f".format(java.util.Locale.ROOT, it.maximumIntrinsicPeakToSeedRatio)}," +
                        "${it.highestIntrinsicExcursionSeed},${it.maximumCancellationDebt},${it.highestDebtSeed}," +
                        "${"%.6f".format(java.util.Locale.ROOT, it.maximumMultiplicativeLog2Growth)}," +
                        it.highestPressureSeed
                )
            }
        }
    )
    val certificateMinimumOddSteps = System.getProperty("collatz.bitPattern.certificateMinOddSteps")
        ?.toInt() ?: 8
    outputDirectory.resolve("launch-certificate-steps.csv").writeText(
        buildString {
            appendLine("seed,stepIndex,source,sourceBinary,shiftedSource,selfAddedThreeN,rawThreeNPlusOne,trailingZeros,destinationOdd,destinationBinary,cumulativeCancellationWord,cumulativeShifts,prefixSourceSuffixBinary,prefixAsymptoticallyContracting,minimumTotalShiftsForContraction,cancellationDebt,multiplicativeLog2Growth,prefixDescentThreshold,destinationBelowSeed")
            launchRecords.asSequence()
                .filter {
                    it.oddStepsToLower >= certificateMinimumOddSteps ||
                        it.isDescentDelayRecord || it.isIntrinsicExcursionRecord
                }
                .forEach { launch ->
                    val certificate = buildInductiveDescentCertificate(launch.seed)
                    val prefix = mutableListOf<Int>()
                    var cumulativeShifts = 0
                    certificate.steps.forEachIndexed { stepIndex, step ->
                        prefix += step.trailingZeros
                        cumulativeShifts += step.trailingZeros
                        val prefixClass = cancellationWordClass(prefix)
                        appendLine(
                            "${launch.seed},$stepIndex,${step.source},${step.source.toString(2)}," +
                                "${step.source shl 1},${step.selfAddedThreeN},${step.rawThreeNPlusOne}," +
                                "${step.trailingZeros},${step.destinationOdd},${step.destinationOdd.toString(2)}," +
                                "\"${prefix.joinToString(",")}\",$cumulativeShifts," +
                                "${prefixClass.sourceSuffixBinary},${prefixClass.asymptoticallyContracting}," +
                                "${prefixClass.minimumTotalShiftsForContraction},${prefixClass.cancellationDebt}," +
                                "${"%.6f".format(java.util.Locale.ROOT, prefixClass.multiplicativeLog2Growth)}," +
                                "${prefixClass.minimumSourceForDescent ?: ""},${step.destinationOdd < launch.seed}"
                        )
                    }
            }
        }
    )
    val coverageMaximumWidth = System.getProperty("collatz.bitPattern.coverageMaxWidth")
        ?.toInt() ?: minOf(width, DEFAULT_BIT_WIDTH)
    val coverageTree = buildResidueCoverageTree(coverageMaximumWidth, maxSteps)
    outputDirectory.resolve("residue-coverage-tree.csv").writeText(
        buildString {
            appendLine("id,parentId,branchBit,width,residue,modulus,suffixBinary,twoAdicLimit,status,representativeSeed,solvedOneException,lowerOddValue,cancellationWord,certificateWidth,certificateResidue,certificateModulus,contractionMargin,reason")
            coverageTree.nodes.forEach { node ->
                appendLine(
                    "${node.id},${node.parentId ?: ""},${node.branchBit ?: ""},${node.width}," +
                        "${node.residue},${node.modulus},${node.suffixBinary},${node.twoAdicLimit ?: ""},${node.status}," +
                        "${node.representativeSeed},${node.solvedOneException},${node.lowerOddValue ?: ""}," +
                        "\"${node.cancellationWord.joinToString(",")}\",${node.certificateWidth ?: ""}," +
                        "${node.certificateResidue ?: ""},${node.certificateModulus ?: ""}," +
                        "${node.contractionMargin ?: ""},\"${node.reason}\""
                )
            }
        }
    )
    outputDirectory.resolve("residue-coverage-summary.csv").writeText(
        buildString {
            appendLine("maximumWidth,totalNodes,certifiedLeaves,openLeaves,persistentAllOnesNodes,certifiedOddSlots,openOddSlots,totalOddSlots")
            appendLine(
                "${coverageTree.maximumWidth},${coverageTree.nodes.size},${coverageTree.certifiedLeaves}," +
                    "${coverageTree.openLeaves},${coverageTree.persistentAllOnesNodes}," +
                    "${coverageTree.certifiedOddSlots},${coverageTree.openOddSlots}," +
                    coverageTree.totalOddSlots
            )
        }
    )
    outputDirectory.resolve("residue-coverage-depth-sweep.csv").writeText(
        buildString {
            appendLine("maximumWidth,totalNodes,certifiedLeaves,openLeaves,persistentAllOnesNodes,certifiedOddSlots,openOddSlots,totalOddSlots,openDensity")
            for (sweepWidth in minOf(8, coverageMaximumWidth)..coverageMaximumWidth) {
                val sweepTree = if (sweepWidth == coverageMaximumWidth) {
                    coverageTree
                } else {
                    buildResidueCoverageTree(sweepWidth)
                }
                val openDensity = sweepTree.openOddSlots.toDouble() / sweepTree.totalOddSlots.toDouble()
                appendLine(
                    "${sweepTree.maximumWidth},${sweepTree.nodes.size},${sweepTree.certifiedLeaves}," +
                        "${sweepTree.openLeaves},${sweepTree.persistentAllOnesNodes}," +
                        "${sweepTree.certifiedOddSlots},${sweepTree.openOddSlots},${sweepTree.totalOddSlots}," +
                        "${"%.8f".format(java.util.Locale.ROOT, openDensity)}"
                )
            }
        }
    )
    outputDirectory.resolve("residue-coverage-frontier-families.csv").writeText(
        buildString {
            appendLine("trailingSourceOnes,forcedInitialSingleShiftSteps,openLeaves,totalSuffixesAtWidth,openFraction,minimumCertificateGap,maximumCertificateGap")
            coverageTree.nodes.asSequence()
                .filter { it.status == ResidueCoverageStatus.OPEN }
                .groupBy { trailingOneCount(it.residue) }
                .toSortedMap()
                .forEach { (trailingOnes, leaves) ->
                    val totalSuffixes = if (trailingOnes == coverageMaximumWidth) {
                        BigInteger.ONE
                    } else {
                        BigInteger.ONE.shiftLeft(coverageMaximumWidth - trailingOnes - 1)
                    }
                    val gaps = leaves.map { (it.certificateWidth ?: coverageMaximumWidth) - coverageMaximumWidth }
                    appendLine(
                        "$trailingOnes,${trailingOnes - 1},${leaves.size},$totalSuffixes," +
                            "${"%.8f".format(java.util.Locale.ROOT, leaves.size / totalSuffixes.toDouble())}," +
                            "${gaps.min()},${gaps.max()}"
                    )
                }
        }
    )
    outputDirectory.resolve("residue-coverage-tree.dot").writeText(residueCoverageTreeDot(coverageTree))
    outputDirectory.resolve("GeneratedCoverage.lean").writeText(residueCoverageTreeLean(coverageTree))
}

fun main() {
    writeBitPatternAnalysis()
}
