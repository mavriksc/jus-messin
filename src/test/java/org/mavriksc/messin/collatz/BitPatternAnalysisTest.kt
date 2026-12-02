package org.mavriksc.messin.collatz

import java.math.BigInteger
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BitPatternAnalysisTest {
    @Test
    fun `even steps move each destination window down by one source bit`() {
        for (value in 2UL..65_534UL step 2) {
            val destination = value shr 1
            val highestDestinationOffset = maxOf(0, bitLength(destination) - 4)
            for (offset in 0..highestDestinationOffset) {
                assertEquals(
                    bitWindowState(value, offset + 1).pattern,
                    bitWindowState(destination, offset).pattern
                )
            }
        }
    }

    @Test
    fun `modulo 16 odd residue partition has the expected trailing-zero classes`() {
        val classes = oddResidueClasses().associateBy { it.sourceResidueMod16 }

        assertEquals(2, classes.getValue(1).minimumTrailingZeros)
        assertEquals(1, classes.getValue(3).minimumTrailingZeros)
        assertEquals(4, classes.getValue(5).minimumTrailingZeros)
        assertFalse(classes.getValue(5).trailingZerosAreExact)
        assertEquals(1, classes.getValue(7).minimumTrailingZeros)
        assertEquals(2, classes.getValue(9).minimumTrailingZeros)
        assertEquals(1, classes.getValue(11).minimumTrailingZeros)
        assertEquals(3, classes.getValue(13).minimumTrailingZeros)
        assertEquals(1, classes.getValue(15).minimumTrailingZeros)
    }

    @Test
    fun `accelerated odd step decreases exactly when at least two shifts are absorbed`() {
        for (value in 3UL..65_535UL step 2) {
            val step = acceleratedOddStep(value)
            assertEquals(step.trailingZeros >= 2, step.decreases, "value=$value")
        }
    }

    @Test
    fun `single-shift odd steps are exactly the three modulo four class`() {
        for (value in 1UL..65_535UL step 2) {
            val step = acceleratedOddStep(value)
            assertEquals(value % 4UL == 3UL, step.trailingZeros == 1, "value=$value")
        }
    }

    @Test
    fun `self shift add and final one reconstruct three n plus one`() {
        for (value in 1UL..65_535UL step 2) {
            val decomposition = decomposeThreeNPlusOne(value)

            assertEquals(value shl 1, decomposition.shiftedSource, "value=$value")
            assertEquals(value * 3UL, decomposition.selfAddedThreeN, "value=$value")
            assertEquals(value * 3UL + 1UL, decomposition.rawThreeNPlusOne, "value=$value")
            assertEquals(
                decomposition.threeNTrailingOnes,
                decomposition.rawThreeNPlusOne.countTrailingZeroBits(),
                "value=$value"
            )
        }
    }

    @Test
    fun `self-add trace follows the finite state transition table`() {
        val transitions = selfAddStateTransitions()
            .associateBy { Triple(it.previousSourceBit, it.carryIn, it.sourceBit) }

        for (value in 1UL..4_095UL) {
            val decomposition = decomposeThreeNPlusOne(value)
            decomposition.selfAddBits.forEach { bit ->
                val previousSourceBit = if (bit.position == 0) 0 else
                    ((value shr (bit.position - 1)) and 1UL).toInt()
                val transition = transitions.getValue(Triple(previousSourceBit, bit.carryIn, bit.sourceBit))
                assertEquals(transition.outputBit, bit.outputBit)
                assertEquals(transition.carryOut, bit.carryOut)
            }
        }
    }

    @Test
    fun `each emitted trailing-one length has exactly one source suffix`() {
        val classes = trailingOneEmissionClasses(16).associateBy { it.trailingOnesInThreeN }

        for (value in 1UL..65_535UL step 2) {
            val decomposition = decomposeThreeNPlusOne(value)
            val trailingOnes = decomposition.threeNTrailingOnes
            val emissionClass = classes.getValue(trailingOnes)
            assertEquals(emissionClass.sourceResidue, value % emissionClass.modulus, "value=$value")
            assertEquals("0" + "1".repeat(trailingOnes), emissionClass.emittedThreeNSuffixBinary)
        }
    }

    @Test
    fun `emission class residues follow the alternating closed form`() {
        trailingOneEmissionClasses(16).forEach { emissionClass ->
            val powerOfTwo = 1UL shl emissionClass.trailingOnesInThreeN
            val multiplier = if (emissionClass.trailingOnesInThreeN % 2 == 0) 1UL else 5UL

            assertEquals(
                (multiplier * powerOfTwo - 1UL) / 3UL,
                emissionClass.sourceResidue
            )
            assertEquals(
                powerOfTwo,
                (3UL * emissionClass.sourceResidue + 1UL) % emissionClass.modulus
            )
        }
    }

    @Test
    fun `emission class carry path outputs its trailing ones and terminating zero`() {
        trailingOneEmissionClasses(16).forEach { emissionClass ->
            val outputsLowToHigh = decomposeThreeNPlusOne(emissionClass.sourceResidue)
                .selfAddBits
                .take(emissionClass.trailingOnesInThreeN + 1)
                .joinToString("") { it.outputBit.toString() }

            assertEquals(
                "1".repeat(emissionClass.trailingOnesInThreeN) + "0",
                outputsLowToHigh,
                "k=${emissionClass.trailingOnesInThreeN}"
            )
        }
    }

    @Test
    fun `consuming a cancellation suffix leaves an affine function of higher bits`() {
        val classes = trailingOneEmissionClasses(16).associateBy { it.trailingOnesInThreeN }

        for (value in 1UL..65_535UL step 2) {
            val step = acceleratedOddStep(value)
            val emissionClass = classes.getValue(step.trailingZeros)
            val quotient = (value - emissionClass.sourceResidue) / emissionClass.modulus
            val destinationConstant = if (step.trailingZeros % 2 == 0) 1UL else 5UL

            assertEquals(6UL * quotient + destinationConstant, step.destinationOdd, "value=$value")
        }
    }

    @Test
    fun `quotient suffix determines the next cancellation class`() {
        val classes = trailingOneEmissionClasses(20).associateBy { it.trailingOnesInThreeN }
        val transitions = emissionClassTransitions(16, 20)
            .associateBy { it.currentTrailingOnes to it.nextTrailingOnes }

        for (value in 3UL..65_535UL step 2) {
            val current = acceleratedOddStep(value)
            val currentClass = classes.getValue(current.trailingZeros)
            val quotient = (value - currentClass.sourceResidue) / currentClass.modulus
            if (current.destinationOdd == 1UL) continue
            val next = acceleratedOddStep(current.destinationOdd)
            val transition = transitions.getValue(current.trailingZeros to next.trailingZeros)

            assertEquals(transition.quotientResidue, quotient % transition.quotientModulus, "value=$value")
        }
    }

    @Test
    fun `finite cancellation word selects one exact source suffix`() {
        for (first in 1..6) {
            for (second in 1..6) {
                for (third in 1..4) {
                    val word = listOf(first, second, third)
                    val wordClass = cancellationWordClass(word)
                    // A few smallest representatives can reach 1 before the whole
                    // finite word is consumed. A high periodic lift tests the exact
                    // suffix class without that terminal-path exception.
                    var value = (wordClass.sourceResidue + wordClass.modulus * 10_000.toBigInteger())
                        .toString().toULong()

                    word.forEach { expectedCancellation ->
                        assertTrue(value > 1UL, "word=$word")
                        val step = acceleratedOddStep(value)
                        assertEquals(expectedCancellation, step.trailingZeros, "word=$word value=$value")
                        value = step.destinationOdd
                    }
                }
            }
        }
    }

    @Test
    fun `all lifts of a cancellation word retain its prefix`() {
        val word = listOf(1, 2, 3, 1)
        val wordClass = cancellationWordClass(word)

        repeat(128) { lift ->
            var value = wordClass.sourceResidue
                .add(wordClass.modulus.multiply(BigInteger.valueOf(lift.toLong())))
                .toString()
                .toULong()
            word.forEach { expectedCancellation ->
                val step = acceleratedOddStep(value)
                assertEquals(expectedCancellation, step.trailingZeros, "lift=$lift value=$value")
                value = step.destinationOdd
            }
        }
    }

    @Test
    fun `cancellation word affine form predicts its block destination`() {
        val words = listOf(
            listOf(1, 1, 2),
            listOf(1, 2, 3, 1),
            listOf(4, 3, 2),
            listOf(2, 2, 2, 2)
        )

        words.forEach { word ->
            val wordClass = cancellationWordClass(word)
            repeat(32) { lift ->
                val source = wordClass.sourceResidue
                    .add(wordClass.modulus.multiply(BigInteger.valueOf(lift.toLong())))
                    .toString()
                    .toULong()
                var destination = source
                word.forEach { destination = acceleratedOddStep(destination).destinationOdd }
                val expectedNumerator = wordClass.affineMultiplier
                    .multiply(source.toString().toBigInteger())
                    .add(wordClass.affineConstant)
                val expectedDestination = expectedNumerator
                    .shiftRight(wordClass.totalShifts)
                    .toString()
                    .toULong()

                assertEquals(expectedDestination, destination, "word=$word source=$source")
                assertEquals(
                    wordClass.minimumSourceForDescent?.let { source.toString().toBigInteger() >= it } ?: false,
                    destination < source,
                    "word=$word source=$source"
                )
            }
        }
    }

    @Test
    fun `noncontracting frontier is complete at every represented prefix`() {
        nonContractingCancellationWords(10).forEach { wordClass ->
            assertFalse(wordClass.asymptoticallyContracting)
            assertTrue(wordClass.cancellationDebt > 0)
            val cutoff = wordClass.minimumNextCancellationForContraction
            assertTrue(cancellationWordClass(wordClass.cancellationWord + cutoff).asymptoticallyContracting)
            if (cutoff > 1) {
                assertFalse(cancellationWordClass(wordClass.cancellationWord + (cutoff - 1)).asymptoticallyContracting)
            }
        }
    }

    @Test
    fun `all-one cancellation prefixes never contract`() {
        for (stepCount in 1..32) {
            val wordClass = cancellationWordClass(List(stepCount) { 1 })
            assertFalse(wordClass.asymptoticallyContracting)
            assertEquals(stepCount, wordClass.totalShifts)
            assertEquals(stepCount, wordClass.oddStepCount)
        }
    }

    @Test
    fun `cancellation debt exactly marks multiplicative contraction`() {
        val words = listOf(
            listOf(1),
            listOf(2),
            listOf(1, 1),
            listOf(1, 2),
            listOf(1, 1, 3),
            listOf(2, 1, 2, 2)
        )

        words.map(::cancellationWordClass).forEach { wordClass ->
            assertEquals(wordClass.affineMultiplier.bitLength(), wordClass.minimumTotalShiftsForContraction)
            assertEquals(
                maxOf(0, wordClass.minimumTotalShiftsForContraction - wordClass.totalShifts),
                wordClass.cancellationDebt
            )
            assertEquals(wordClass.cancellationDebt == 0, wordClass.asymptoticallyContracting)
        }
    }

    @Test
    fun `contracting word exception count matches explicit class members`() {
        val wordClass = cancellationWordClass(listOf(1, 1, 3))
        assertTrue(wordClass.asymptoticallyContracting)
        val threshold = wordClass.minimumSourceForDescent ?: error("Expected a descent threshold")
        var explicitExceptions = BigInteger.ZERO
        var value = if (wordClass.sourceResidue <= BigInteger.ONE) {
            wordClass.sourceResidue.add(wordClass.modulus)
        } else {
            wordClass.sourceResidue
        }
        while (value < threshold) {
            explicitExceptions = explicitExceptions.add(BigInteger.ONE)
            value = value.add(wordClass.modulus)
        }

        assertEquals(explicitExceptions, wordClass.exceptionalMemberCount)
    }

    @Test
    fun `small contracting words have no valid non-descending arithmetic exceptions`() {
        for (first in 1..5) {
            for (second in 1..5) {
                for (third in 1..5) {
                    val wordClass = cancellationWordClass(listOf(first, second, third))
                    if (!wordClass.asymptoticallyContracting) continue
                    val audit = auditCancellationWordExceptions(wordClass)
                    assertTrue(audit.auditComplete, "word=${wordClass.cancellationWord}")
                    assertEquals(0, audit.validNonDescendingCount, "word=${wordClass.cancellationWord}")
                    assertEquals(0, audit.unexpectedDescendingCount, "word=${wordClass.cancellationWord}")
                }
            }
        }
    }

    @Test
    fun `bounded odd seeds attach to a lower strong-induction value`() {
        for (seed in 3UL..4_095UL step 2) {
            val certificate = buildInductiveDescentCertificate(seed)
            assertTrue(certificate.lowerOddValue < seed, "seed=$seed")
            assertEquals(seed, certificate.steps.first().source)
            certificate.steps.zipWithNext().forEach { (current, next) ->
                assertEquals(current.destinationOdd, next.source, "seed=$seed")
            }
            assertEquals(certificate.lowerOddValue, certificate.steps.last().destinationOdd)
            assertEquals(
                certificate.steps.map { it.trailingZeros },
                certificate.cancellationWordClass.cancellationWord
            )
            assertEquals(
                certificate.cancellationWordClass.sourceResidue,
                seed.toString().toBigInteger().mod(certificate.cancellationWordClass.modulus),
                "seed=$seed"
            )
            assertTrue(seed.toString().toBigInteger() >= certificate.cancellationWordClass.minimumSourceForDescent!!)
            val launch = buildLaunchRecord(seed)
            assertEquals(launch.oddStepsToLower, launch.firstContractingPrefixOddSteps, "seed=$seed")
            assertEquals(0, launch.contractingPrefixToLowerGap, "seed=$seed")
        }
    }

    @Test
    fun `residue coverage tree is an exact binary partition with explicit open leaves`() {
        val tree = buildResidueCoverageTree(maximumWidth = 8)
        val root = tree.nodes.single { it.parentId == null }
        assertEquals(1, root.width)
        assertEquals(1UL, root.residue)
        assertEquals(tree.totalOddSlots, tree.certifiedOddSlots + tree.openOddSlots)

        val childrenByParent = tree.nodes.filter { it.parentId != null }.groupBy { it.parentId }
        tree.nodes.filter { it.status == ResidueCoverageStatus.SPLIT }.forEach { parent ->
            val children = childrenByParent.getValue(parent.id).sortedBy { it.branchBit }
            assertEquals(listOf(0, 1), children.map { it.branchBit })
            assertEquals(parent.width + 1, children[0].width)
            assertEquals(parent.residue, children[0].residue)
            assertEquals(parent.residue + parent.modulus, children[1].residue)
        }
        tree.nodes.filter { it.status == ResidueCoverageStatus.CERTIFIED }.forEach { leaf ->
            assertTrue(leaf.certificateWidth!! <= leaf.width)
            assertTrue(leaf.lowerOddValue!! < leaf.representativeSeed)
            assertEquals(
                leaf.certificateResidue,
                leaf.representativeSeed.toString().toBigInteger().mod(leaf.certificateModulus)
            )
        }
        tree.nodes.filter { it.status == ResidueCoverageStatus.OPEN }.forEach { leaf ->
            assertEquals(tree.maximumWidth, leaf.width)
        }
        val allOnesNodes = tree.nodes.filter { it.twoAdicLimit == "-1" }
        assertEquals((1..tree.maximumWidth).toList(), allOnesNodes.map { it.width })
        allOnesNodes.forEach { node ->
            assertEquals(node.modulus - 1UL, node.residue)
            assertFalse(node.status == ResidueCoverageStatus.CERTIFIED)
            assertTrue(node.cancellationWord.take(node.width - 1).all { it == 1 })
        }
    }

    @Test
    fun `coverage graph distinguishes certified split and open nodes`() {
        val graph = residueCoverageTreeDot(buildResidueCoverageTree(maximumWidth = 6))

        assertTrue(graph.startsWith("digraph collatz_residue_coverage"))
        assertTrue("#B7E4C7" in graph)
        assertTrue("#DDEBF7" in graph)
        assertTrue("#F4ACB7" in graph)
    }

    @Test
    fun `Lean coverage export proves leaves but gates the root theorem on completeness`() {
        val tree = buildResidueCoverageTree(maximumWidth = 3)
        val lean = residueCoverageTreeLean(tree)

        assertTrue(tree.openLeaves > 0)
        assertTrue(lean.startsWith("import Collatz.RawCollatz"))
        assertTrue("theorem generatedCoverageLeavesSound" in lean)
        assertTrue("theorem generatedCoverageIncomplete" in lean)
        assertFalse("theorem generatedOddClassSolvedOrDescends" in lean)
        assertFalse("theorem generatedEveryOddReachesOne" in lean)
        assertFalse("theorem generatedEveryPositiveRawCollatzReachesOne" in lean)
        tree.nodes.filter { it.status == ResidueCoverageStatus.CERTIFIED }.forEach { node ->
            assertTrue("theorem certificate_${node.id}_realizes" in lean)
            assertTrue("theorem certificate_${node.id}_sound" in lean)
        }
    }

    @Test
    fun `classic 27 launch retains its path and excursion measurements`() {
        val launch = buildLaunchRecord(27UL)

        assertEquals(111, launch.totalRawStepsToOne)
        assertEquals(9_232UL, launch.peakRawValue)
        assertTrue(launch.lowerOddValue < launch.seed)
        assertTrue(launch.peakBitGrowth > 0)
        assertTrue(launch.cancellationWordToLower.size > 1)
        assertTrue(launch.firstContractingPrefixOddSteps > 0)
        assertTrue(launch.contractingPrefixToLowerGap >= 0)
        assertTrue(launch.maximumPressurePrefix.isNotEmpty())
    }

    @Test
    fun `launch record flags are monotone records in seed order`() {
        val records = collectLaunchRecords(1_023UL)
        var longestPath = -1
        var highestPeak = 0UL
        records.forEach { record ->
            assertEquals(record.totalRawStepsToOne > longestPath, record.isTotalPathRecord)
            assertEquals(record.peakRawValue > highestPeak, record.isPeakValueRecord)
            longestPath = maxOf(longestPath, record.totalRawStepsToOne)
            highestPeak = maxOf(highestPeak, record.peakRawValue)
        }
    }

    @Test
    fun `trailing one clump predicts the complete single-shift run`() {
        for (start in 1UL..65_535UL step 2) {
            var value = start
            var actualRunLength = 0
            while (value != 1UL) {
                val step = acceleratedOddStep(value)
                if (step.trailingZeros != 1) break
                actualRunLength++
                value = step.destinationOdd
            }

            assertEquals(trailingOneCount(start) - 1, actualRunLength, "start=$start")
        }
    }

    @Test
    fun `trailing one clump ends at the closed-form value and then forces descent`() {
        for (start in 3UL..65_535UL step 2) {
            val resolution = resolveTrailingOneClump(start)
            val q = (start + 1UL) shr resolution.trailingOnes
            var threeToRunLength = 1UL
            repeat(resolution.singleShiftSteps) { threeToRunLength *= 3UL }
            val expectedRunEnd = 2UL * threeToRunLength * q - 1UL

            assertEquals(expectedRunEnd, resolution.valueAfterSingleShiftRun, "start=$start")
            assertEquals(1UL, resolution.valueAfterSingleShiftRun % 4UL, "start=$start")
            assertTrue(resolution.terminatingTrailingZeros >= 2, "start=$start")
            assertEquals(
                resolution.terminatingTrailingZeros >= resolution.requiredTerminatingTrailingZeros,
                resolution.blockDecreases,
                "start=$start"
            )
        }
    }

    @Test
    fun `parametric trailing-one block classes reproduce the exact trajectory`() {
        for (trailingOnes in 1..8) {
            for (terminalValuation in 1..8) {
                val block = trailingOneBlockClass(trailingOnes, terminalValuation)
                val q = (block.qResidue + block.qModulus * BigInteger.TEN).toString().toULong()
                var threePower = 1UL
                repeat(trailingOnes) { threePower *= 3UL }
                val source = (1UL shl trailingOnes) * q - 1UL
                var current = source

                repeat(trailingOnes - 1) {
                    val step = acceleratedOddStep(current)
                    assertEquals(1, step.trailingZeros, "r=$trailingOnes s=$terminalValuation")
                    current = step.destinationOdd
                }
                val terminatingStep = acceleratedOddStep(current)
                assertEquals(terminalValuation + 1, terminatingStep.trailingZeros)
                assertEquals((threePower * q - 1UL) shr terminalValuation, terminatingStep.destinationOdd)
            }
        }
    }

    @Test
    fun `terminal valuation gives the sharp asymptotic contraction boundary`() {
        for (trailingOnes in 1..32) {
            val minimum = minimumTerminalValuationForTrailingOneContraction(trailingOnes)
            assertTrue(trailingOneBlockClass(trailingOnes, minimum).asymptoticallyContracting)
            if (minimum > 1) {
                assertFalse(trailingOneBlockClass(trailingOnes, minimum - 1).asymptoticallyContracting)
            }
        }
    }

    @Test
    fun `three-parameter family class gives the exact next cofactor transition`() {
        for (sourceTrailingOnes in 1..6) {
            for (terminalValuation in 1..6) {
                for (destinationTrailingOnes in 1..6) {
                    val transition = trailingOneFamilyTransitionClass(
                        sourceTrailingOnes,
                        terminalValuation,
                        destinationTrailingOnes
                    )
                    val lift = 10.toBigInteger()
                    val q = transition.qResidue + transition.qModulus * lift
                    val source = (BigInteger.ONE.shiftLeft(sourceTrailingOnes) * q - BigInteger.ONE)
                        .toString().toULong()
                    val observation = observeTrailingOneFamilyTransition(source)

                    assertEquals(sourceTrailingOnes, observation.sourceTrailingOnes)
                    assertEquals(terminalValuation, observation.terminalValuation)
                    assertEquals(destinationTrailingOnes, observation.destinationTrailingOnes)
                    assertEquals(
                        transition.destinationQResidue + transition.destinationQStep * lift,
                        observation.destinationQ.toString().toBigInteger()
                    )
                    assertTrue(observation.sourceQResidueMatches)
                }
            }
        }
    }

    @Test
    fun `block paths preserve the odd-step descent certificate`() {
        for (seed in 3UL..1_023UL step 2) {
            val blockPath = buildTrailingOneBlockPathRecord(seed)
            val certificate = buildInductiveDescentCertificate(seed)
            assertEquals(certificate.lowerOddValue, blockPath.lowerOddValue, "seed=$seed")
            assertEquals(certificate.steps.size, blockPath.oddStepsToLower, "seed=$seed")
            assertTrue(blockPath.blocksToLower <= blockPath.oddStepsToLower)
        }
    }

    @Test
    fun `two-adic pressure bounds repeated noncontracting family states`() {
        val bound = repeatedFamilyStateEscapeBound(2, 1, 16_383.toBigInteger())
        assertEquals(16_384.toBigInteger(), bound.pressureValue)
        assertEquals(14, bound.pressureTwoAdicValuation)
        assertEquals(4, bound.maximumAdditionalConsecutiveRepeats)

        val path = buildTrailingOneBlockPathRecord(65_531UL)
        assertEquals(5, path.maximumConsecutiveRepeatedParameterState)
        assertEquals(0, path.minimumRepeatedStateBoundSlack)
    }

    @Test
    fun `family cycle fixed-point audit accepts only the trivial one cycle`() {
        val trivial = auditFamilyCycle(listOf(FamilyParameterState(1, 1)))
        assertEquals("TRIVIAL_ONE_CYCLE", trivial.status)
        assertEquals(BigInteger.ONE, trivial.candidateQ)
        assertEquals(BigInteger.ONE, trivial.candidateSource)
        assertTrue(trivial.exactCycle)

        val expanding = auditFamilyCycle(listOf(FamilyParameterState(2, 1)))
        assertEquals("NONCONTRACTING_NO_POSITIVE_FIXED_POINT", expanding.status)
        assertFalse(expanding.exactCycle)

        val observations = (3UL..1_023UL step 2).map(::observeTrailingOneFamilyTransition)
        val audits = enumerateObservedFamilyCycles(observations, maximumCycleLength = 2)
        assertTrue(audits.none { it.status == "EXACT_NONTRIVIAL_CYCLE" })
    }

    @Test
    fun `seed families cover repeated widths and every sliding offset`() {
        assertEquals(60, repeatedNibbleSeeds().size)
        assertEquals(195, slidingNibbleSeeds().size)
        assertTrue(repeatedNibbleSeeds().all { it.value > 0UL })
        assertTrue(slidingNibbleSeeds().all { it.value > 0UL })
    }

    @Test
    fun `packed binary Collatz agrees with unsigned exact steps`() {
        val boundaryValues = listOf(
            1UL,
            3UL,
            27UL,
            (1UL shl 63) - 1UL,
            (1UL shl 63) + 1UL,
            ULong.MAX_VALUE
        )
        boundaryValues.forEach { source ->
            val packed = SimdBinaryCollatz.fromBinaryString(source.toString(2))
            val expectedRaw = source.toString().toBigInteger().multiply(3.toBigInteger()).add(BigInteger.ONE)
            val cancelled = expectedRaw.lowestSetBit
            val expected = expectedRaw.shiftRight(cancelled)
            val step = packed.acceleratedOddStepInPlace()

            assertEquals(cancelled, step.cancelledBits, "source=$source")
            assertEquals(expected.toString(2), packed.toBinaryString(), "source=$source")
        }
    }

    @Test
    fun `packed multi-lane trajectories agree with BigInteger`() {
        val random = Random(0xC011A72L)
        listOf(65, 127, 128, 129, 257, 513, 4_097).forEach { width ->
            var expected = BigInteger(width, random).setBit(width - 1).setBit(0)
            val packed = SimdBinaryCollatz.fromBinaryString(expected.toString(2))
            repeat(40) { stepIndex ->
                val raw = expected.multiply(BigInteger.valueOf(3)).add(BigInteger.ONE)
                val cancelled = raw.lowestSetBit
                expected = raw.shiftRight(cancelled)
                val actual = packed.acceleratedOddStepInPlace()
                assertEquals(cancelled, actual.cancelledBits, "width=$width step=$stepIndex")
                assertEquals(expected.toString(2), packed.toBinaryString(), "width=$width step=$stepIndex")
            }
        }
    }

    @Test
    fun `packed binary strings round trip across lane boundaries`() {
        val values = listOf(
            "0",
            "1",
            "1" + "0".repeat(63) + "1",
            "1" + "01".repeat(80),
            "1".repeat(257)
        )
        values.forEach { binary ->
            val packed = SimdBinaryCollatz.fromBinaryString(binary)
            assertEquals(binary.trimStart('0').ifEmpty { "0" }, packed.toBinaryString())
        }
    }

    @Test
    fun `packed accelerated step accepts an arbitrary even binary string`() {
        val packed = SimdBinaryCollatz.fromBinaryString("101" + "0".repeat(130))
        val step = packed.acceleratedStepInPlace()
        assertEquals(130, step.cancelledBits)
        assertEquals("101", packed.toBinaryString())
        assertTrue(packed.isOdd)
    }

    @Test
    fun `deterministic million-bit seed remains exact width and odd`() {
        val first = SimdBinaryCollatz.deterministicRandom(1_000_000, 1234L)
        val second = SimdBinaryCollatz.deterministicRandom(1_000_000, 1234L)
        assertEquals(1_000_000, first.bitLength)
        assertTrue(first.isOdd)
        assertEquals(first.fingerprint(), second.fingerprint())
        val step = first.acceleratedOddStepInPlace()
        assertTrue(step.cancelledBits >= 1)
        assertTrue(first.isOdd)
    }

    @Test
    fun `wide launch analysis finds the first exact contracting prefix`() {
        val profile = analyzeWideLaunches(
            intArrayOf(1, 1, 1, 4, 2),
            intArrayOf(100, 101, 102, 103, 104)
        )
        val longest = profile.longestExceptions.first()
        assertEquals(4, profile.maximumDelay)
        assertEquals(2, profile.maximumDebt)
        assertEquals(1, longest.startStep)
        assertEquals(100, longest.sourceBitLength)
        assertEquals(listOf(1, 1, 1, 4), longest.cancellationWord)
        assertEquals(7, longest.totalCancelledBits)
    }

    @Test
    fun `cancellation residue lifts reconstruct every longer suffix`() {
        val allOnes = cancellationResidueLiftProfile(List(12) { 1 })
        assertEquals(0, allOnes.zeroLiftCount)
        assertEquals(BigInteger.ONE.shiftLeft(13).subtract(BigInteger.ONE), allOnes.sourceResidue)

        val mixedWord = listOf(1, 2, 1, 3, 2, 4)
        val mixed = cancellationResidueLiftProfile(mixedWord)
        val exactClass = cancellationWordClass(mixedWord)
        assertEquals(exactClass.sourceResidue, mixed.sourceResidue)
        assertEquals(exactClass.modulus, mixed.sourceModulus)
        assertEquals(mixedWord.size, mixed.totalLiftCount)
    }

    @Test
    fun `noncontracting word probability sums exact composition classes`() {
        assertEquals(0.5, endpointNoncontractingWordProbability(1), 1e-15)
        assertEquals(0.5, endpointNoncontractingWordProbability(2), 1e-15)
        assertEquals(0.3125, endpointNoncontractingWordProbability(3), 1e-15)
        assertTrue(endpointNoncontractingWordProbability(160) < 1e-4)
        assertEquals(
            listOf(0.5, 0.375, 0.25),
            noncontractingPrefixSurvivalProbabilities(3)
        )
    }

    @Test
    fun `launch width scan partitions exact bit widths`() {
        val records = scanLaunchWidthRecords(2, 8)
        assertEquals((2..8).toList(), records.map { it.bitWidth })
        records.forEach { record ->
            assertEquals(1L shl (record.bitWidth - 2), record.oddSeedsInspected)
            assertTrue(bitLength(record.longestDelaySeed) == record.bitWidth)
            assertTrue(record.longestContractionDelay > 0)
        }
    }

    @Test
    fun `bit lift induction coverage is an exact partition`() {
        val coverage = scanBitLiftInductionCoverage(10)
        coverage.forEach { row ->
            assertEquals(
                row.newOddSeeds,
                row.inheritedCertificates + row.boundaryCases + row.terminalBaseCases
            )
            assertEquals(1L, row.terminalBaseCases)
        }
        assertTrue(coverage.last().inheritedCertificates > coverage.last().boundaryCases)
    }

    @Test
    fun `bit lift boundary cases equal the adaptive residue frontier`() {
        for (baseWidth in 3..10) {
            val tree = buildResidueCoverageTree(baseWidth)
            val lift = scanBitLiftInductionCoverage(baseWidth + 1).last()
            assertEquals(tree.openOddSlots, lift.boundaryCases.toBigInteger(), "width=$baseWidth")
            assertEquals(
                tree.certifiedOddSlots,
                (lift.inheritedCertificates + lift.terminalBaseCases).toBigInteger(),
                "width=$baseWidth"
            )
        }
    }

    @Test
    fun `repeated C launch family contains the 24-bit record`() {
        val record = scanRepeatedNibbleLaunchFamily(0xC, "67", 4).last()
        assertEquals("CCCC67", record.seedHex)
        assertEquals(13_421_671.toBigInteger(), record.seed)
        assertEquals(181, record.oddStepsToLower)
        assertEquals(165, record.terminalZeroResidueLiftRun)
    }

    @Test
    fun `high repeated nibble cannot change a prefix before its modulus boundary`() {
        val family = scanRepeatedNibbleLaunchFamily(0xC, "67", 5)
        val split = analyzeRepeatedPatternBoundarySplit(family[3], family[4])
        assertEquals("CCCC67", split.baseSeedHex)
        assertEquals("CCCCC67", split.liftedSeedHex)
        assertTrue(split.actualCommonSteps >= split.guaranteedCommonSteps)
        assertEquals(split.predictedDifferenceValuation, split.differenceValuationAfterCommonPrefix)
        assertEquals("SPLIT", split.status)
        assertEquals(-161, split.delayChange)
    }

    @Test
    fun `CCCC67 is the dominant bounded repeated-pattern resonance`() {
        val grid = scanRepeatedNibbleSuffixGrid(maximumRepeatCount = 5)
        val resonance = findRepeatedPatternResonances(grid).first()
        assertEquals("CCCC67", resonance.seedHex)
        assertEquals(159, resonance.rise)
        assertEquals(161, resonance.fall)
        assertEquals(159, resonance.prominence)
    }
}
