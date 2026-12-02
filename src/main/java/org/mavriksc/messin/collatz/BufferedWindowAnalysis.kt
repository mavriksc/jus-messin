package org.mavriksc.messin.collatz

/** Fixed bit positions, displayed most significant first: HHHH|CCCCCCCC|LLLL. */
data class BufferedCollatzWindow(val bits: Int) {
    init { require(bits in 0..0xFFFF) }

    val core: Int get() = (bits ushr 4) and 0xFF
    val highBuffer: Int get() = bits ushr 12
    val lowBuffer: Int get() = bits and 0xF

    override fun toString(): String = bits.toString(2).padStart(16, '0').let {
        "${it.take(4)}|${it.substring(4, 12)}|${it.takeLast(4)}"
    }
}

data class BufferedWindowBranch(
    val source: BufferedCollatzWindow,
    val destination: BufferedCollatzWindow,
    val hypotheticalOnesBit: Int,
    val incomingBit: Int,
    val carryIn: Int?,
    val outgoingBits: Int
) {
    val operation: String get() = if (hypotheticalOnesBit == 0) "n / 2 (right)" else "n + (n << 1) + 1 (left/add)"
}

/**
 * Local abstraction of a window strictly above the actual ones place (offset >= 4).
 * The parity bit is external, NOT bit zero of this window. Each step branches on it.
 *
 * Even: shift right, taking an unknown high bit into bit 15. The high buffer supplies
 * the core's incoming bit. Odd: add the window to its left-shifted copy, taking an
 * unknown low source bit into that copy and a binary addition carry from below.
 * The low buffer supplies the core's shifted bit; addition carries may travel farther.
 * The +1 happens at the actual ones place and is included in the boundary carry;
 * adding another 1 here would be incorrect. Overflow leaves the high edge.
 *
 * These are raw Collatz steps: the odd result is not immediately divided by two.
 * Boundary choices are nondeterministic, not equally likely events. Repeated steps
 * forget external bits and their history, so paths are an overapproximation of real
 * integer trajectories. In particular, this is not a convergence/cycle proof.
 */
fun branchBufferedWindow(window: BufferedCollatzWindow): List<BufferedWindowBranch> = buildList {
    for (highBit in 0..1) {
        add(BufferedWindowBranch(window,
            BufferedCollatzWindow((window.bits ushr 1) or (highBit shl 15)),
            0, highBit, null, window.bits and 1))
    }
    for (lowBit in 0..1) for (carry in 0..1) {
        val sum = window.bits + (window.bits shl 1) + lowBit + carry
        add(BufferedWindowBranch(window, BufferedCollatzWindow(sum and 0xFFFF),
            1, lowBit, carry, sum ushr 16))
    }
}

/** All 256 possible buffer contexts for one of the 256 core patterns. */
fun bufferedWindowContexts(core: Int): Set<BufferedCollatzWindow> {
    require(core in 0..0xFF)
    return (0..15).flatMap { high ->
        (0..15).map { low -> BufferedCollatzWindow((high shl 12) or (core shl 4) or low) }
    }.toSet()
}

data class BufferedWindowLayer(val step: Int, val windows: Set<BufferedCollatzWindow>) {
    val cores: Set<Int> get() = windows.map { it.core }.toSortedSet()
}

data class BufferedCoreOneStepSummary(
    val core: Int,
    val parity: Int,
    val destinationCores: Set<Int>
)

/** Enumerate every core, all 256 end-buffer settings, and every local branch. */
fun enumerateBufferedCoreTransitions(): List<BufferedCoreOneStepSummary> =
    (0..0xFF).flatMap { core ->
        (0..1).map { parity ->
            val outputs = bufferedWindowContexts(core).asSequence()
                .flatMap { branchBufferedWindow(it).asSequence() }
                .filter { it.hypotheticalOnesBit == parity }
                .map { it.destination.core }
                .toSortedSet()
            BufferedCoreOneStepSummary(core, parity, outputs)
        }
    }

/** Run the existing exact odd-residue descent checker and show its uncovered leaves. */
fun printResidueCertificateReport(width: Int) {
    require(width in 1..61)
    val tree = buildResidueCoverageTree(maximumWidth = width)
    val open = tree.nodes.filter { it.status == ResidueCoverageStatus.OPEN }
    println("Exact odd-residue certificate coverage through $width low bits")
    println("nodes=${tree.nodes.size} certifiedLeaves=${tree.certifiedLeaves} openLeaves=${tree.openLeaves}")
    println("certifiedOddClasses=${tree.certifiedOddSlots} openOddClasses=${tree.openOddSlots} " +
        "totalOddClasses=${tree.totalOddSlots}")
    println("persistentMinusOneLeaves=${tree.persistentAllOnesNodes}")
    println("Unresolved residue classes (suffix, representative, reason):")
    open.take(32).forEach { node ->
        println("${node.suffixBinary} (${node.representativeSeed}): ${node.reason}")
    }
    if (open.size > 32) println("... ${open.size - 32} additional open leaves")
}

/** Merge equal windows at each depth to bound storage to 65,536 states per layer. */
fun analyzeBufferedCore(core: Int, steps: Int): Sequence<BufferedWindowLayer> {
    require(steps >= 0)
    val initial = bufferedWindowContexts(core)
    return sequence {
        var frontier = initial
        yield(BufferedWindowLayer(0, frontier))
        repeat(steps) { depth ->
            frontier = frontier.flatMap { branchBufferedWindow(it).map { branch -> branch.destination } }.toSet()
            yield(BufferedWindowLayer(depth + 1, frontier))
        }
    }
}

/** Run all one-step core transitions with `all`, or a selected core and depth. */
fun main(args: Array<String>) {
    if (args.firstOrNull() == "coverage") {
        require(args.size <= 2) { "Usage: BufferedWindowAnalysisKt coverage [width: 1..61]" }
        printResidueCertificateReport(args.getOrNull(1)?.toInt() ?: 8)
        return
    }
    if (args.singleOrNull() == "all") {
        val summaries = enumerateBufferedCoreTransitions()
        println("core parity destination-cores")
        summaries.forEach { row ->
            println("${row.core.toString(2).padStart(8, '0')} ${row.parity} " +
                row.destinationCores.joinToString(",") { it.toString(2).padStart(8, '0') })
        }
        println("Rows=${summaries.size}; distinct (core, parity, output) triples=" +
            summaries.sumOf { it.destinationCores.size })
        return
    }
    require(args.size <= 2) { "Usage: BufferedWindowAnalysisKt [all | coverage [width] | core: 0..255 [steps]]" }
    val core = args.getOrNull(0)?.toInt() ?: 85
    val steps = args.getOrNull(1)?.toInt() ?: 4
    println("16-bit local Collatz abstraction: HHHH|CCCCCCCC|LLLL; external parity and boundary bits")
    println("Paths overapproximate integer trajectories; branch counts are not probabilities.")
    for (layer in analyzeBufferedCore(core, steps)) {
        println("step=${layer.step} windows=${layer.windows.size} cores=${layer.cores.size}: " +
            layer.cores.joinToString(" ") { it.toString(2).padStart(8, '0') })
    }
    val example = bufferedWindowContexts(core).first()
    println("Example branches from $example:")
    branchBufferedWindow(example).forEach {
        println("${it.operation}: in=${it.incomingBit} carry=${it.carryIn ?: "-"} -> ${it.destination}")
    }
}
