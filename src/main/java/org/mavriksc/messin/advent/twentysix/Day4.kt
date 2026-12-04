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
    // and the remainder is the index. but we dont need  the actual pattern just the length right now
    val ans = input.sumOf { line ->
        val indices = line.mapIndexed { index, ch -> Pair(ch, index) }
            .filterNot { it.first == '?' }
            .groupBy({ it.first }, { it.second })
        var instructionLength = indices.size - 1
        if (instructionLength == -1) {
            1
        } else {
            do {
                instructionLength++
                val thing = indices.mapValues {
                    it.value.map { index -> index % instructionLength }.toSet()
                }
                val allSetsSizeSum = thing.values.sumOf { it.size }
                val unionSetsSize = thing.values.flatten().toSet().size
            } while (instructionLength < line.length && allSetsSizeSum != unionSetsSize)
            instructionLength
        }
    }
    println(ans)

}


fun day4partTwo(input: List<String>) {
    day4partOne(listOf(input.joinToString("")))
}
