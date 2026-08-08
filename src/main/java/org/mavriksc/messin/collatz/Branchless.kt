package org.mavriksc.messin.collatz

import java.io.File

/**
 * Returns the Collatz path from [start] through 1.
 *
 * The even/odd step is selected with a bit mask rather than a conditional
 * branch. Arithmetic uses normal [ULong] overflow semantics.
 */
fun branchlessCollatz(start: ULong): List<ULong> {
    require(start > 1UL) { "Collatz start must be positive." }

    var current = start
    val path = buildList {
        do {
            add(current)
            val oddMask = 0UL - (current and 1UL)
            val evenStep = current shr 1
            val oddStep = (current shl 1) + current + 1UL
            current = (evenStep and oddMask.inv()) or (oddStep and oddMask)
        } while (current != 1UL)
    }

    return path
}

private val branchlessCache = mutableMapOf<ULong, List<ULong>>(1UL to emptyList())

/**
 * Returns the Collatz path from [start], reusing the cached tail when a
 * previously encountered value is reached.
 */
fun cachedBranchless(start: ULong): List<ULong> {
    require(start > 1UL) { "Collatz start must be positive." }

    val traversed = mutableListOf<ULong>()
    var current = start
    var tail = branchlessCache[current]

    while (tail == null) {
        traversed += current
        val oddMask = 0UL - (current and 1UL)
        val evenStep = current shr 1
        val oddStep = (current shl 1) + current + 1UL
        current = (evenStep and oddMask.inv()) or (oddStep and oddMask)
        tail = branchlessCache[current]
    }

    var completedTail: List<ULong> = tail
    for (index in traversed.lastIndex downTo 0) {
        completedTail = listOf(traversed[index]) + completedTail
        branchlessCache[traversed[index]] = completedTail
    }

    return completedTail
}

private val expandedBranchlessCache = mutableMapOf<ULong, List<ULong>>(1UL to emptyList())

private fun completeExpandedPath(
    traversed: List<ULong>,
    cachedValue: ULong,
    cachedTail: List<ULong>
): List<ULong> {
    var completedTail = if (cachedValue == 1UL) {
        cachedTail
    } else {
        listOf(cachedValue) + cachedTail
    }
    for (index in traversed.lastIndex downTo 0) {
        expandedBranchlessCache[traversed[index]] = completedTail
        completedTail = listOf(traversed[index]) + completedTail
    }
    return completedTail
}

/**
 * Returns a cached Collatz path with the intermediate values used by
 * [LongPaths.kt]. The terminal 1 is not included.
 */
fun cachedBranchlessWithIntermediates(start: ULong): List<ULong> {
    require(start > 1UL) { "Collatz start must be positive." }

    val traversed = mutableListOf<ULong>()
    var current = start
    var currentAlreadyTraversed = false

    while (true) {
        if (!currentAlreadyTraversed) {
            expandedBranchlessCache[current]?.let { cachedTail ->
                return completeExpandedPath(traversed, current, cachedTail)
            }
            traversed += current
        }
        currentAlreadyTraversed = false

        if (current and 1UL == 0UL) {
            current = current shr 1
            continue
        }

        val originalValue = current
        current = current shl 1
        expandedBranchlessCache[current]?.let { cachedTail ->
            return completeExpandedPath(traversed, current, cachedTail)
        }
        traversed += current

        current += originalValue
        expandedBranchlessCache[current]?.let { cachedTail ->
            return completeExpandedPath(traversed, current, cachedTail)
        }
        traversed += current

        current += 1UL
        expandedBranchlessCache[current]?.let { cachedTail ->
            return completeExpandedPath(traversed, current, cachedTail)
        }
        traversed += current
        currentAlreadyTraversed = true
    }
}

fun naiveCollatz(start: ULong): List<ULong> {
    require(start > 1UL) { "Collatz start must be positive." }

    var current = start
    return buildList {
        do {
            add(current)
            if (current % 2UL == 0UL) {
                current /= 2UL
            } else {
                current = current * 3UL + 1UL
            }
        } while (current != 1UL)
    }

}

private fun ULong.toLongPathsCell(decimalWidth: Int, radix: Int, radixWidth: Int): String =
    "${toString().padStart(decimalWidth, ' ')} : ${toColoredString(radix, radixWidth)} : ${countOneBits()}"

private fun writeEightBitLeafLogs() {
    val radix = 2
    val paths = (2UL..255UL)
        .map { start -> start to cachedBranchlessWithIntermediates(start) }
    val leafPaths = paths.filter { (start, _) ->
        paths.none { (otherStart, otherPath) ->
            otherStart != start && start in otherPath
        }
    }

    val largestValue = leafPaths.asSequence()
        .flatMap { it.second.asSequence() }
        .maxOrNull()
        ?: error("No leaf Collatz paths were generated.")
    val decimalWidth = largestValue.toString().length
    val radixWidth = largestValue.toString(radix).length
    val outputDirectory = File("collatz-out")
    require(outputDirectory.exists() || outputDirectory.mkdirs()) {
        "Could not create output directory: ${outputDirectory.absolutePath}"
    }

    outputDirectory.listFiles { file -> file.isFile && file.extension == "log" }
        ?.forEach { file ->
            require(file.delete()) {
                "Could not remove stale output file: ${file.absolutePath}"
            }
        }

    leafPaths.forEach { (start, path) ->
        outputDirectory.resolve("$start.log").writeText(
            path.joinToString("\n") {
                it.toLongPathsCell(decimalWidth, radix, radixWidth)
            } + "\n"
        )
    }
}

fun main() {
    writeEightBitLeafLogs()
}
