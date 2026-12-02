package org.mavriksc.messin.collatz

import java.io.File

data class SplitPatternRecord(
    val bitLength: Int,
    val seed: ULong,
    val lowerBaseBits: Int,
    val lowerBaseWidth: Int,
    val upperTopBits: Int,
    val upperTopWidth: Int,
    val firstCancellation: Int,
    val secondCancellation: Int,
    val afterFirstOdd: ULong,
    val afterSecondOdd: ULong,
    val sourceFactors: List<FactorPower>,
    val afterFirstFactors: List<FactorPower>,
    val afterSecondFactors: List<FactorPower>,
    val factorsReappearingAfterTwo: List<FactorPower>,
    val factorExponentChangesAfterTwo: List<String>,
    val eligibleReappearingFactors: List<FactorPower>,
    val peakRawValueBeforeFirstLower: ULong,
    val peakRawBitLengthBeforeFirstLower: Int,
    val additionalBitsBeforeFirstLower: Int,
    val peakOddStepBeforeFirstLower: Int,
    val oddStepsToFirstLower: Int,
    val cancellationWordToFirstLower: List<Int>
)

private fun factorMapCache() = mutableMapOf<Long, List<FactorPower>>()

/**
 * Split each odd seed into low/base and high/top halves. For every seed, inspect
 * the first two accelerated odd transitions, then measure its excursion until its
 * odd trajectory first falls below the seed.
 */
fun analyzeSplitPatternFactors(minWidth: Int = 8, maxWidth: Int = 16): List<SplitPatternRecord> {
    require(minWidth in 3..30 && maxWidth in minWidth..30)
    val factorCache = factorMapCache()
    val records = mutableListOf<SplitPatternRecord>()

    fun factors(value: ULong): List<FactorPower> = factorCache.getOrPut(value.toLong()) {
        factorize(value.toLong())
    }

    for (width in minWidth..maxWidth) {
        val lowerWidth = width / 2
        val upperWidth = width - lowerWidth
        val lowerMask = (1UL shl lowerWidth) - 1UL
        val firstSeed = (1UL shl (width - 1)) or 1UL
        val endExclusive = 1UL shl width
        for (seed in firstSeed until endExclusive step 2L) {
            val first = acceleratedOddStep(seed)
            val second = acceleratedOddStep(first.destinationOdd)
            val sourceFactors = factors(seed)
            val afterFirstFactors = factors(first.destinationOdd)
            val afterSecondFactors = factors(second.destinationOdd)
            val sourceSupport = sourceFactors.map { it.prime }.toSet()
            val firstSupport = afterFirstFactors.map { it.prime }.toSet()
            val secondSupport = afterSecondFactors.map { it.prime }.toSet()
            check(sourceSupport.intersect(firstSupport).isEmpty()) {
                "Odd neighbors unexpectedly share a prime factor: seed=$seed"
            }
            check(firstSupport.intersect(secondSupport).isEmpty()) {
                "Consecutive odd destinations unexpectedly share a prime factor: seed=$seed"
            }

            val overlap = sourceSupport.intersect(secondSupport)
            val firstCancellationDivisor = (1L shl first.trailingZeros) + 3L
            val eligible = factors(firstCancellationDivisor.toULong()).map { it.prime }.toSet()
            // 2^a(3m+1) = 9n + 2^a + 3, so for p|n, p reappears iff p|(2^a+3).
            check(overlap == sourceSupport.intersect(eligible)) {
                "Two-step factor overlap violates p | (2^a + 3): seed=$seed, a=${first.trailingZeros}, overlap=$overlap, eligible=$eligible"
            }

            var current = seed
            var peakRaw = seed
            var peakOddStep = 0
            var oddSteps = 0
            val cancellationWord = mutableListOf<Int>()
            while (current >= seed) {
                check(oddSteps < 10_000) { "No lower odd value found for $seed within 10,000 odd steps." }
                val step = acceleratedOddStep(current)
                if (step.rawThreeNPlusOne > peakRaw) {
                    peakRaw = step.rawThreeNPlusOne
                    peakOddStep = oddSteps + 1
                }
                cancellationWord += step.trailingZeros
                current = step.destinationOdd
                oddSteps++
            }

            records += SplitPatternRecord(
                bitLength = width,
                seed = seed,
                lowerBaseBits = (seed and lowerMask).toInt(),
                lowerBaseWidth = lowerWidth,
                upperTopBits = (seed shr lowerWidth).toInt(),
                upperTopWidth = upperWidth,
                firstCancellation = first.trailingZeros,
                secondCancellation = second.trailingZeros,
                afterFirstOdd = first.destinationOdd,
                afterSecondOdd = second.destinationOdd,
                sourceFactors = sourceFactors,
                afterFirstFactors = afterFirstFactors,
                afterSecondFactors = afterSecondFactors,
                factorsReappearingAfterTwo = afterSecondFactors.filter { it.prime in sourceSupport },
                factorExponentChangesAfterTwo = afterSecondFactors.filter { it.prime in sourceSupport }.map { after ->
                    val before = sourceFactors.single { it.prime == after.prime }
                    "${after.prime}:${before.exponent}->${after.exponent}"
                },
                eligibleReappearingFactors = factors(firstCancellationDivisor.toULong()).filter { it.prime in sourceSupport },
                peakRawValueBeforeFirstLower = peakRaw,
                peakRawBitLengthBeforeFirstLower = bitLength(peakRaw),
                additionalBitsBeforeFirstLower = bitLength(peakRaw) - width,
                peakOddStepBeforeFirstLower = peakOddStep,
                oddStepsToFirstLower = oddSteps,
                cancellationWordToFirstLower = cancellationWord
            )
        }
    }
    return records
}

private fun factorText(factors: List<FactorPower>): String =
    factors.joinToString(" * ") { "${it.prime}^${it.exponent}" }.ifEmpty { "1" }

private fun pnsTerms(value: Long): String = primeNumberSystemTerms(value)
    .joinToString(" ") { "${it.primeIndex}:${it.exponent}" }

private fun cell(value: String): String = "\"${value.replace("\"", "\"\"")}\""

private data class HalfPatternStats(
    val width: Int,
    val kind: String,
    val pattern: Int,
    val count: Int,
    val maximumExtraBits: Int,
    val maximumClearSteps: Int,
    val meanExtraBits: Double,
    val meanClearSteps: Double,
    val seedsWithTwoStepFactorOverlap: Int,
    val mostCommonReappearingPrimes: String,
    val meanFirstCancellation: Double,
    val maximumFirstCancellation: Int,
    val meanSecondCancellation: Double,
    val maximumSecondCancellation: Int
)

private fun halfPatternStats(records: List<SplitPatternRecord>): List<HalfPatternStats> = records
    .flatMap { row -> listOf(Triple(row.bitLength, "BASE", row.lowerBaseBits), Triple(row.bitLength, "TOP", row.upperTopBits)) }
    .distinct()
    .map { (width, kind, pattern) ->
            val rows = records.filter { row -> row.bitLength == width &&
                if (kind == "BASE") row.lowerBaseBits == pattern else row.upperTopBits == pattern
            }
            val commonPrimes = rows.flatMap { it.factorsReappearingAfterTwo }.groupingBy { it.prime }
                .eachCount().entries.sortedWith(compareByDescending<Map.Entry<java.math.BigInteger, Int>> { it.value }.thenBy { it.key })
                .take(5).joinToString(" ") { "${it.key}:${it.value}" }
            HalfPatternStats(
                width = width,
                kind = kind,
                pattern = pattern,
                count = rows.size,
                maximumExtraBits = rows.maxOf { it.additionalBitsBeforeFirstLower },
                maximumClearSteps = rows.maxOf { it.oddStepsToFirstLower },
                meanExtraBits = rows.map { it.additionalBitsBeforeFirstLower }.average(),
                meanClearSteps = rows.map { it.oddStepsToFirstLower }.average(),
                seedsWithTwoStepFactorOverlap = rows.count { it.factorsReappearingAfterTwo.isNotEmpty() },
                mostCommonReappearingPrimes = commonPrimes,
                meanFirstCancellation = rows.map { it.firstCancellation }.average(),
                maximumFirstCancellation = rows.maxOf { it.firstCancellation },
                meanSecondCancellation = rows.map { it.secondCancellation }.average(),
                maximumSecondCancellation = rows.maxOf { it.secondCancellation }
            )
        }

fun writeSplitPatternFactorAnalysis(
    minWidth: Int = 8,
    maxWidth: Int = 16,
    outputDirectory: File = File("build/collatz-split-factor-analysis")
) {
    val records = analyzeSplitPatternFactors(minWidth, maxWidth)
    outputDirectory.mkdirs()
    outputDirectory.resolve("two-step-factor-overlap.csv").writeText(buildString {
        appendLine("bitLength,seed,lowerBaseBits,lowerBasePattern,upperTopBits,upperTopPattern,firstCancellation,secondCancellation,afterFirstOdd,afterSecondOdd,sourceFactors,afterFirstFactors,afterSecondFactors,reappearingAfterTwo,factorExponentChangesAfterTwo,eligibleFrom2PowAPlus3,sourceQuasiTerms,afterFirstQuasiTerms,afterSecondQuasiTerms,peakRawBeforeFirstLower,peakBitLength,additionalBits,peakOddStep,oddStepsToFirstLower,cancellationWord")
        records.forEach { row ->
            val base = row.lowerBaseBits.toString(2).padStart(row.lowerBaseWidth, '0')
            val top = row.upperTopBits.toString(2).padStart(row.upperTopWidth, '0')
            appendLine(listOf(
                row.bitLength.toString(), row.seed.toString(), row.lowerBaseBits.toString(), base,
                row.upperTopBits.toString(), top, row.firstCancellation.toString(), row.secondCancellation.toString(),
                row.afterFirstOdd.toString(), row.afterSecondOdd.toString(), cell(factorText(row.sourceFactors)),
                cell(factorText(row.afterFirstFactors)), cell(factorText(row.afterSecondFactors)),
                cell(factorText(row.factorsReappearingAfterTwo)), cell(row.factorExponentChangesAfterTwo.joinToString(" ")),
                cell(factorText(row.eligibleReappearingFactors)),
                cell(pnsTerms(row.seed.toLong())), cell(pnsTerms(row.afterFirstOdd.toLong())), cell(pnsTerms(row.afterSecondOdd.toLong())),
                row.peakRawValueBeforeFirstLower.toString(), row.peakRawBitLengthBeforeFirstLower.toString(),
                row.additionalBitsBeforeFirstLower.toString(), row.peakOddStepBeforeFirstLower.toString(),
                row.oddStepsToFirstLower.toString(), cell(row.cancellationWordToFirstLower.joinToString(" "))
            ).joinToString(","))
        }
    })

    val summaries = records.groupBy { it.bitLength }.toSortedMap()
    outputDirectory.resolve("bit-length-base-top-summary.csv").writeText(buildString {
        appendLine("bitLength,seeds,maximumExtraBits,highestExcursionSeeds,maximumOddStepsToClear,longestClearSeeds,sharedExtremeSeeds,pearsonExcursionClearCorrelation,twoStepFactorOverlapSeeds,topReappearingPrimes")
        summaries.forEach { (width, rows) ->
            val highest = rows.filter { it.additionalBitsBeforeFirstLower == rows.maxOf { r -> r.additionalBitsBeforeFirstLower } }
            val longest = rows.filter { it.oddStepsToFirstLower == rows.maxOf { r -> r.oddStepsToFirstLower } }
            val x = rows.map { it.additionalBitsBeforeFirstLower.toDouble() }
            val y = rows.map { it.oddStepsToFirstLower.toDouble() }
            val corr = correlation(x, y)
            val common = rows.flatMap { it.factorsReappearingAfterTwo }.groupingBy { it.prime }.eachCount()
                .entries.sortedWith(compareByDescending<Map.Entry<java.math.BigInteger, Int>> { it.value }.thenBy { it.key })
                .take(8).joinToString(" ") { "${it.key}:${it.value}" }
            appendLine("$width,${rows.size},${highest.first().additionalBitsBeforeFirstLower}," +
                "${cell(highest.joinToString(" ") { it.seed.toString() })},${longest.first().oddStepsToFirstLower}," +
                "${cell(longest.joinToString(" ") { it.seed.toString() })}," +
                "${cell(highest.map { it.seed }.intersect(longest.map { it.seed }.toSet()).joinToString(" "))}," +
                "${"%.5f".format(java.util.Locale.ROOT, corr)}," +
                "${rows.count { it.factorsReappearingAfterTwo.isNotEmpty()}},${cell(common)}")
        }
    })
    outputDirectory.resolve("base-top-pattern-summary.csv").writeText(buildString {
        appendLine("bitLength,half,pattern,seedCount,maxAdditionalBits,maxOddStepsToClear,meanAdditionalBits,meanOddStepsToClear,meanFirstCancellation,maxFirstCancellation,meanSecondCancellation,maxSecondCancellation,seedsWithTwoStepFactorOverlap,commonReappearingPrimes")
        halfPatternStats(records).sortedWith(compareBy<HalfPatternStats> { it.width }.thenBy { it.kind }.thenBy { it.pattern })
            .forEach { row ->
                val patternWidth = if (row.kind == "BASE") row.width / 2 else row.width - row.width / 2
                appendLine("${row.width},${row.kind},${row.pattern.toString(2).padStart(patternWidth, '0')},${row.count}," +
                    "${row.maximumExtraBits},${row.maximumClearSteps}," +
                    "${"%.5f".format(java.util.Locale.ROOT, row.meanExtraBits)}," +
                    "${"%.5f".format(java.util.Locale.ROOT, row.meanClearSteps)}," +
                    "${"%.4f".format(java.util.Locale.ROOT, row.meanFirstCancellation)},${row.maximumFirstCancellation}," +
                    "${"%.4f".format(java.util.Locale.ROOT, row.meanSecondCancellation)},${row.maximumSecondCancellation}," +
                    "${row.seedsWithTwoStepFactorOverlap},${cell(row.mostCommonReappearingPrimes)}")
            }
    })

    println("Split-bit-pattern and two-step factor analysis ($minWidth..$maxWidth bits)")
    println("Every seed is split into lower/base and upper/top halves; factors are compared at n, T(n), and T^2(n).")
    println("width seeds maxExtra highestSeeds maxClearSteps longestSeeds sameSeedBoth correlation overlapSeeds")
    summaries.forEach { (width, rows) ->
        val highest = rows.filter { it.additionalBitsBeforeFirstLower == rows.maxOf { r -> r.additionalBitsBeforeFirstLower } }
        val longest = rows.filter { it.oddStepsToFirstLower == rows.maxOf { r -> r.oddStepsToFirstLower } }
        println("$width ${rows.size} ${highest.first().additionalBitsBeforeFirstLower} " +
            "${highest.joinToString(",") { it.seed.toString() }} ${longest.first().oddStepsToFirstLower} " +
            "${longest.joinToString(",") { it.seed.toString() }} " +
            "${highest.map { it.seed }.intersect(longest.map { it.seed }.toSet()).joinToString(",")} " +
            "${"%.3f".format(java.util.Locale.ROOT, correlation(rows.map { it.additionalBitsBeforeFirstLower.toDouble() }, rows.map { it.oddStepsToFirstLower.toDouble() }))} " +
            rows.count { it.factorsReappearingAfterTwo.isNotEmpty() })
    }
    println("CSV reports: ${outputDirectory.path}")
}

private fun correlation(x: List<Double>, y: List<Double>): Double {
    val xm = x.average()
    val ym = y.average()
    val covariance = x.indices.sumOf { (x[it] - xm) * (y[it] - ym) }
    val xx = x.sumOf { (it - xm) * (it - xm) }
    val yy = y.sumOf { (it - ym) * (it - ym) }
    return if (xx == 0.0 || yy == 0.0) 0.0 else covariance / kotlin.math.sqrt(xx * yy)
}

fun main(args: Array<String>) {
    require(args.size <= 3) { "Usage: CollatzSplitPatternAnalysisKt [minWidth maxWidth outputDirectory]" }
    writeSplitPatternFactorAnalysis(
        args.getOrNull(0)?.toInt() ?: 8,
        args.getOrNull(1)?.toInt() ?: 16,
        File(args.getOrNull(2) ?: "build/collatz-split-factor-analysis")
    )
}
