package org.mavriksc.messin.collatz

import java.io.File
import java.math.BigInteger

data class BitLengthExcursionLeader(
    val bitLength: Int,
    val seed: ULong,
    val peakRawValue: ULong,
    val peakRawBitLength: Int,
    val additionalBits: Int,
    val peakOddStep: Int,
    val oddStepsToFirstLower: Int,
    val firstLowerOdd: ULong,
    val cancellationWord: List<Int>,
    val cancellationClassModulus: BigInteger?,
    val cancellationClassResidue: BigInteger?,
    val classContractionMargin: BigInteger?,
    val classMinimumSourceForDescent: BigInteger?
)

data class BitLengthExcursionSummary(
    val bitLength: Int,
    val seedCount: Int,
    val maximumAdditionalBits: Int,
    val leaderCount: Int,
    val leaders: List<BitLengthExcursionLeader>,
    val maximumClearOddSteps: Int,
    val longestClearSeeds: List<ULong>,
    val sharedExtremeSeeds: List<ULong>,
    val maxAdditionalBitsAmongLongestClear: Int,
    val maxClearStepsAmongHighestExcursion: Int,
    val excursionClearCorrelation: Double
)

data class FactorPathRow(
    val bitLength: Int,
    val rank: Int,
    val seed: ULong,
    val step: Int,
    val sourceOdd: ULong,
    val destinationOdd: ULong,
    val cancelledBits: Int,
    val sourceFactorization: String,
    val destinationFactorization: String,
    val sourceFactorCount: Int,
    val destinationFactorCount: Int,
    val sharedFactorCount: Int,
    val removedPrimeFactors: String,
    val addedPrimeFactors: String,
    val sourceQuasiDigits: String,
    val destinationQuasiDigits: String
)

/**
 * For every odd seed of each requested bit length, measures the largest raw 3n+1
 * value before the accelerated odd trajectory first drops below its seed. It then
 * factors the top seeds' odd-step paths and records support-set changes and the
 * repository's prime-number-system encoding for each endpoint.
 */
fun analyzeFactorExcursions(minWidth: Int, maxWidth: Int, topPerWidth: Int): Pair<List<BitLengthExcursionSummary>, List<FactorPathRow>> {
    require(minWidth in 3..30 && maxWidth in minWidth..30) { "Widths must be in 3..30 for exact Long factorization." }
    require(topPerWidth > 0)
    val summaries = mutableListOf<BitLengthExcursionSummary>()
    val factorRows = mutableListOf<FactorPathRow>()

    for (width in minWidth..maxWidth) {
        val firstSeed = (1UL shl (width - 1)) or 1UL
        val endExclusive = 1UL shl width
        val candidates = mutableListOf<BitLengthExcursionLeader>()
        var seedCount = 0
        for (seed in firstSeed until endExclusive step 2L) {
            seedCount++
            var current = seed
            var peakRaw = seed
            var peakStep = 0
            var oddSteps = 0
            val cancellationWord = mutableListOf<Int>()
            while (current >= seed) {
                check(oddSteps < 10_000) { "No lower odd value found for $seed within 10,000 odd steps." }
                val step = acceleratedOddStep(current)
                if (step.rawThreeNPlusOne > peakRaw) {
                    peakRaw = step.rawThreeNPlusOne
                    peakStep = oddSteps + 1
                }
                cancellationWord += step.trailingZeros
                current = step.destinationOdd
                oddSteps++
            }
            candidates += BitLengthExcursionLeader(
                bitLength = width,
                seed = seed,
                peakRawValue = peakRaw,
                peakRawBitLength = bitLength(peakRaw),
                additionalBits = bitLength(peakRaw) - width,
                peakOddStep = peakStep,
                oddStepsToFirstLower = oddSteps,
                firstLowerOdd = current,
                cancellationWord = cancellationWord,
                cancellationClassModulus = null,
                cancellationClassResidue = null,
                classContractionMargin = null,
                classMinimumSourceForDescent = null
            )
        }

        val maximumAdditionalBits = candidates.maxOf { it.additionalBits }
        val leadersWithoutClass = candidates.asSequence()
            .filter { it.additionalBits == maximumAdditionalBits }
            .sortedWith(compareByDescending<BitLengthExcursionLeader> { it.peakRawValue }
                .thenBy { it.oddStepsToFirstLower }
                .thenBy { it.seed })
            .toList()
        val leaders = leadersWithoutClass.map { leader ->
            val wordClass = cancellationWordClass(leader.cancellationWord)
            check(leader.seed.toString().toBigInteger().mod(wordClass.modulus) == wordClass.sourceResidue)
            leader.copy(
                cancellationClassModulus = wordClass.modulus,
                cancellationClassResidue = wordClass.sourceResidue,
                classContractionMargin = BigInteger.ONE.shiftLeft(wordClass.totalShifts)
                    .subtract(wordClass.affineMultiplier),
                classMinimumSourceForDescent = wordClass.minimumSourceForDescent
            )
        }
        val maximumClearOddSteps = candidates.maxOf { it.oddStepsToFirstLower }
        val longestClearSeeds = candidates.filter { it.oddStepsToFirstLower == maximumClearOddSteps }
            .map { it.seed }.sorted()
        val sharedExtremeSeeds = leaders.map { it.seed }.intersect(longestClearSeeds.toSet()).sorted()
        summaries += BitLengthExcursionSummary(
            bitLength = width,
            seedCount = seedCount,
            maximumAdditionalBits = maximumAdditionalBits,
            leaderCount = leaders.size,
            leaders = leaders,
            maximumClearOddSteps = maximumClearOddSteps,
            longestClearSeeds = longestClearSeeds,
            sharedExtremeSeeds = sharedExtremeSeeds,
            maxAdditionalBitsAmongLongestClear = candidates
                .filter { it.oddStepsToFirstLower == maximumClearOddSteps }.maxOf { it.additionalBits },
            maxClearStepsAmongHighestExcursion = leaders.maxOf { it.oddStepsToFirstLower },
            excursionClearCorrelation = pearsonCorrelation(
                candidates.map { it.additionalBits.toDouble() },
                candidates.map { it.oddStepsToFirstLower.toDouble() }
            )
        )

        leaders.take(topPerWidth).forEachIndexed { index, leader ->
            var current = leader.seed
            var stepIndex = 1
            while (current >= leader.seed) {
                val step = acceleratedOddStep(current)
                val sourceFactors = factorize(current.toLong())
                val destinationFactors = factorize(step.destinationOdd.toLong())
                val sourceSupport = sourceFactors.map { it.prime }.toSet()
                val destinationSupport = destinationFactors.map { it.prime }.toSet()
                factorRows += FactorPathRow(
                    bitLength = width,
                    rank = index + 1,
                    seed = leader.seed,
                    step = stepIndex,
                    sourceOdd = current,
                    destinationOdd = step.destinationOdd,
                    cancelledBits = step.trailingZeros,
                    sourceFactorization = formatFactors(sourceFactors),
                    destinationFactorization = formatFactors(destinationFactors),
                    sourceFactorCount = sourceSupport.size,
                    destinationFactorCount = destinationSupport.size,
                    sharedFactorCount = (sourceSupport intersect destinationSupport).size,
                    removedPrimeFactors = (sourceSupport - destinationSupport).sorted().joinToString(" * "),
                    addedPrimeFactors = (destinationSupport - sourceSupport).sorted().joinToString(" * "),
                    sourceQuasiDigits = quasiTerms(current.toLong()),
                    destinationQuasiDigits = quasiTerms(step.destinationOdd.toLong())
                )
                current = step.destinationOdd
                stepIndex++
            }
        }
    }
    return summaries to factorRows
}

private fun formatFactors(factors: List<FactorPower>): String =
    factors.joinToString(" * ") { "${it.prime}^${it.exponent}" }.ifEmpty { "1" }

private fun longestRunOfOnes(word: List<Int>): Int {
    var current = 0
    var longest = 0
    word.forEach { value ->
        current = if (value == 1) current + 1 else 0
        longest = maxOf(longest, current)
    }
    return longest
}

private fun pearsonCorrelation(left: List<Double>, right: List<Double>): Double {
    val leftMean = left.average()
    val rightMean = right.average()
    val covariance = left.indices.sumOf { (left[it] - leftMean) * (right[it] - rightMean) }
    val leftSquares = left.sumOf { (it - leftMean) * (it - leftMean) }
    val rightSquares = right.sumOf { (it - rightMean) * (it - rightMean) }
    return if (leftSquares == 0.0 || rightSquares == 0.0) 0.0 else covariance / kotlin.math.sqrt(leftSquares * rightSquares)
}

/** Sparse, lossless prime-index terms; unlike a decimal scalar this handles exponents above 9. */
private fun quasiTerms(value: Long): String = primeNumberSystemTerms(value)
    .joinToString(" ") { "${it.primeIndex}:${it.exponent}" }

private fun csvCell(value: String): String = "\"${value.replace("\"", "\"\"")}\""

fun writeFactorExcursionAnalysis(
    minWidth: Int = 8,
    maxWidth: Int = 16,
    topPerWidth: Int = 5,
    outputDirectory: File = File("build/collatz-factor-excursion")
) {
    val (summaries, factorRows) = analyzeFactorExcursions(minWidth, maxWidth, topPerWidth)
    outputDirectory.mkdirs()
    outputDirectory.resolve("bit-length-excursions.csv").writeText(buildString {
        appendLine("bitLength,oddSeedsInspected,maximumAdditionalBits,numberOfTiedLeaders,leaderSeeds,maximumOddStepsToClear,longestClearSeeds,sharedExtremeSeeds,maxAdditionalBitsAmongLongestClear,maxClearStepsAmongHighestExcursion,pearsonExcursionClearCorrelation")
        summaries.forEach { row ->
            appendLine("${row.bitLength},${row.seedCount},${row.maximumAdditionalBits},${row.leaderCount}," +
                csvCell(row.leaders.joinToString(" ") { it.seed.toString() }) + "," +
                "${row.maximumClearOddSteps},${csvCell(row.longestClearSeeds.joinToString(" "))}," +
                "${csvCell(row.sharedExtremeSeeds.joinToString(" "))},${row.maxAdditionalBitsAmongLongestClear}," +
                "${row.maxClearStepsAmongHighestExcursion},${"%.6f".format(java.util.Locale.ROOT, row.excursionClearCorrelation)}")
        }
    })
    outputDirectory.resolve("excursion-leaders.csv").writeText(buildString {
        appendLine("bitLength,rank,seed,seedBinary,peakRawValue,peakRawBinary,peakRawBitLength,additionalBits,peakOddStep,oddStepsToFirstLower,firstLowerOdd,cancellationWord,totalCancelledBits,singleShiftSteps,longestSingleShiftRun,classModulus,classResidue,contractionMargin,minimumSourceForDescent,seedMeetsThreshold")
        summaries.forEach { summary ->
            summary.leaders.take(topPerWidth).forEachIndexed { index, row ->
                appendLine("${row.bitLength},${index + 1},${row.seed},${row.seed.toString(2)}," +
                    "${row.peakRawValue},${row.peakRawValue.toString(2)},${row.peakRawBitLength},${row.additionalBits}," +
                    "${row.peakOddStep},${row.oddStepsToFirstLower},${row.firstLowerOdd}," +
                    csvCell(row.cancellationWord.joinToString(" ")) + "," +
                    "${row.cancellationWord.sumOf { it }},${row.cancellationWord.count { it == 1 }}," +
                    "${longestRunOfOnes(row.cancellationWord)},${row.cancellationClassModulus},${row.cancellationClassResidue}," +
                    "${row.classContractionMargin},${row.classMinimumSourceForDescent}," +
                    "${row.classMinimumSourceForDescent?.let { row.seed.toString().toBigInteger() >= it }}")
            }
        }
    })
    outputDirectory.resolve("leader-path-factor-changes.csv").writeText(buildString {
        appendLine("bitLength,rank,seed,step,sourceOdd,destinationOdd,cancelledBits,sourceFactors,destinationFactors,sourceFactorCount,destinationFactorCount,sharedFactorCount,removedPrimeFactors,addedPrimeFactors,sourceQuasiPrimeIndexTerms,destinationQuasiPrimeIndexTerms")
        factorRows.forEach { row ->
            appendLine(listOf(
                row.bitLength.toString(), row.rank.toString(), row.seed.toString(), row.step.toString(),
                row.sourceOdd.toString(), row.destinationOdd.toString(), row.cancelledBits.toString(),
                csvCell(row.sourceFactorization), csvCell(row.destinationFactorization),
                row.sourceFactorCount.toString(), row.destinationFactorCount.toString(), row.sharedFactorCount.toString(),
                csvCell(row.removedPrimeFactors), csvCell(row.addedPrimeFactors),
                csvCell(row.sourceQuasiDigits), csvCell(row.destinationQuasiDigits)
            ).joinToString(","))
        }
    })

    outputDirectory.resolve("factor-change-summary.csv").writeText(buildString {
        appendLine("bitLength,leaderSteps,unchangedFactorSets,meanSourceFactorCount,meanDestinationFactorCount,meanSharedFactors")
        factorRows.groupBy { it.bitLength }.toSortedMap().forEach { (width, rows) ->
            val unchanged = rows.count { it.sourceFactorCount == it.destinationFactorCount && it.sharedFactorCount == it.sourceFactorCount }
            appendLine("$width,${rows.size},$unchanged," +
                "${"%.3f".format(java.util.Locale.ROOT, rows.map { it.sourceFactorCount }.average())}," +
                "${"%.3f".format(java.util.Locale.ROOT, rows.map { it.destinationFactorCount }.average())}," +
                "${"%.3f".format(java.util.Locale.ROOT, rows.map { it.sharedFactorCount }.average())}")
        }
    })

    println("Bit-length excursion and factor analysis")
    println("Inspected odd seeds at widths $minWidth..$maxWidth; wrote ${factorRows.size} factor-path rows to ${outputDirectory.path}")
    println("width seeds maxExtra longestClearSteps sameSeedBoth maxExtraAtLongest Pearson(extra,clear)")
    summaries.forEach { row ->
        println("${row.bitLength} ${row.seedCount} ${row.maximumAdditionalBits} ${row.maximumClearOddSteps} " +
            "${row.sharedExtremeSeeds.joinToString(",")} ${row.maxAdditionalBitsAmongLongestClear} " +
            "${"%.3f".format(java.util.Locale.ROOT, row.excursionClearCorrelation)}")
    }
    println("Factor-set transitions along tied leader paths (not all seeds):")
    factorRows.groupBy { it.bitLength }.toSortedMap().forEach { (width, rows) ->
        val unchanged = rows.count { it.sourceFactorCount == it.destinationFactorCount && it.sharedFactorCount == it.sourceFactorCount }
        val shared = rows.sumOf { it.sharedFactorCount }.toDouble() / rows.size
        println("$width bits: ${rows.size} odd steps, $unchanged unchanged factor sets, mean shared factors=${"%.2f".format(java.util.Locale.ROOT, shared)}")
    }
}

fun main(args: Array<String>) {
    require(args.size <= 4) { "Usage: CollatzFactorExcursionAnalysisKt [minWidth maxWidth topPerWidth outputDirectory]" }
    writeFactorExcursionAnalysis(
        minWidth = args.getOrNull(0)?.toInt() ?: 8,
        maxWidth = args.getOrNull(1)?.toInt() ?: 16,
        topPerWidth = args.getOrNull(2)?.toInt() ?: 5,
        outputDirectory = File(args.getOrNull(3) ?: "build/collatz-factor-excursion")
    )
}
