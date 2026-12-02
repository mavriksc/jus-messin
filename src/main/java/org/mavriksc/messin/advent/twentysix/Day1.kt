package org.mavriksc.messin.advent.twentysix

import org.mavriksc.messin.random.readFile

fun main() {
    val sampleOrInput = "input"
    val input = "advent/twentysix/${sampleOrInput}1.txt".readFile()
    day1partOne(input)
    day1partTwo(input)
}

fun day1partOne(input: List<String>) {
    val ans = input.groupingBy { it }
        .eachCount().toList().sortedBy { it.second }
        .takeLast(3).map { it.first.toInt() }
        .foldRight(1 ){acc, i -> acc * i}
    println(ans)
}

fun day1partTwo(input: List<String>) {
    val ans = input.groupingBy { it }
        .eachCount().toList().sortedBy { it.second }
        .take(3).map { it.first.toInt() }
        .foldRight(1 ){acc, i -> acc * i}
    println(ans)
}
