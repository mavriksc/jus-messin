package org.mavriksc.messin.advent.twentysix

import org.mavriksc.messin.random.readFile

private val waypoints = "roygbv".mapIndexed { index, ch -> Pair(ch, index) }.toMap()


fun main() {
    val sampleOrInput = "input"
    val input = "advent/twentysix/${sampleOrInput}2.txt".readFile()
    day2partOne(input)
    day2partTwo(input)
}

fun day2partOne(input: List<String>) {
    input.forEach { line ->
        //if next index is the same or less than the last we need to go to the next set
        var total = 0
        var lastIndex = 0
        line.forEach { ch ->
            val currentIndex = waypoints[ch]!!
            total += if (lastIndex < currentIndex) {
                currentIndex - lastIndex
            } else {
                6 - lastIndex + currentIndex
            }
            lastIndex = currentIndex
        }
        println(total)
    }

}

fun day2partTwo(input: List<String>) {
    val order = "rvbgyo"
    input.forEach { line ->
        var total = 0
        var lastLetterIndex = 0
        val wpMap = line.groupingBy { it }.eachCount()
        // letter count -1 *6 + last letter to this letter dist ( which is 6 if on r and less after)
        order.forEachIndexed { index, ch ->
            wpMap[ch]?.let { count ->
                total += (count - 1) * 6
                val lastToThis = 6 - (index - lastLetterIndex)
                total += lastToThis
                lastLetterIndex = index
            }
        }
        println(total)
    }
}
