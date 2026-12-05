package org.mavriksc.messin.advent.twentysix

import org.mavriksc.messin.random.readFile

fun main() {
    val sampleOrInput = "input"
    val input = "advent/twentysix/${sampleOrInput}4.txt".readFile()
    day4partOne(input)
    day4partTwo(input)
}

fun day4partOne(input: List<String>) {
    //the number of unique letters is the minimum instruction length and barcode len is maximum
    // map letters to indices.
    // from min pattern len to max pattern len. mod index by pattern len.
    // as long as each letter has a disjoint set of remainders that is the length of the instruction
    // and the remainder is the index. but we don't need  the actual pattern just the length right now
    val ans = input.sumOf { line ->
        val indices = line.mapIndexed { index, ch -> Pair(ch, index) }
            .filterNot { it.first == '?' }
            .groupBy({ it.first }, { it.second })
        var instructionLength = indices.size
        if (indices.isEmpty()) {
            1
        } else {
            while (instructionLength < line.length) {
                val thing = indices.mapValues {
                    it.value.map { index -> index % instructionLength }.toSet()
                }
                val allSetsSizeSum = thing.values.sumOf { it.size }
                val unionSetsSize = thing.values.flatten().toSet().size
                if (allSetsSizeSum == unionSetsSize) break
                instructionLength++
            }
            instructionLength
        }
    }
    println(ans)

}


fun day4partTwo(input: List<String>) {
    day4partOne(listOf(input.joinToString("")))
}

/*
 * Array alternative: keep the same search over candidate instruction lengths k.
 * For each k, create an array of k unset slots and walk through the barcode.
 * Skip '?'. A known letter belongs in slot index % k: store it if unset, or
 * reject k immediately if that slot already contains a different letter.
 * Positions with the same remainder must agree on their known letter.
 *
 * This checks the same rule as the remainder sets, but avoids building maps,
 * sets, flattened collections, and unions for every candidate. It can also
 * stop checking a candidate as soon as a conflict appears.
 * Both approaches take O(n^2) worst-case time across all candidate lengths
 * and O(n) extra space, but the array version should be faster in practice.
 */
fun day4partOneArray(input: List<String>) {
    val ans = input.sumOf { line ->
        var instructionLength = line.filterNot { it == '?' }.toSet().size.coerceAtLeast(1)
        // Full barcode length is always valid, so it needs no conflict check.
        while (instructionLength < line.length) {
            val slots = CharArray(instructionLength)
            var valid = true
            for ((index, ch) in line.withIndex()) {
                if (ch == '?') continue
                val slot = index % instructionLength
                if (slots[slot] == '\u0000') {
                    slots[slot] = ch
                } else if (slots[slot] != ch) {
                    valid = false
                    break
                }
            }
            if (valid) break
            instructionLength++
        }
        instructionLength
    }
    println(ans)
}
