package org.mavriksc.messin.advent.twentysix

import org.mavriksc.messin.random.readFile
import kotlin.math.min

fun main() {
    val sampleOrInput = "input"
    val input = "advent/twentysix/${sampleOrInput}3.txt".readFile()
    day3partOne(input)
    day3partTwo(input)
}

fun day3partOne(input: List<String>) {
    // for all points except last row and col.
    // determine max size square possible
    // from 1 to max size  check corners if all # squares++
    val rows = input.lastIndex
    val cols = input[0].lastIndex
    val ans = input.dropLast(1).mapIndexed { row, data ->
        data.dropLast(1).mapIndexed { col, ch ->
            val maxSize = min(rows - row, cols - col)
            if (ch == '#') {
                (1..maxSize).sumOf { size -> pointAndSizeAllTrees(row, col, size, input) }
            } else 0
        }.sum()
    }.sum()
    println(ans)
}

fun pointAndSizeAllTrees(row: Int, col: Int, size: Int, input: List<String>): Int {
    return if (input[row + size][col] == '#' && input[row][col + size] == '#' && input[row + size][col + size] == '#') 1 else 0
}

fun calculateRotations(row: Int, col: Int, rows: Int, cols: Int, input: List<String>): Int {
    //dist from left is max drop, dist from right is max shift. drop + shift <= distance from bottom
    // given a drop and shift  a possible square is [row][col], [row+drop][col+shift], [row+drop+shift][col+shift-drop],[row+shift][col-drop]
    val maxDrop = col
    val maxShift = cols - col
    val maxHeight = rows - row
    return (1..maxDrop).sumOf { drop ->
        (1..maxShift).sumOf { shift ->
            if (drop + shift <= maxHeight) {
                if (input[row][col] == '#' && input[row + drop][col + shift] == '#' && input[row + drop + shift][col + shift - drop] == '#' && input[row + shift][col - drop] == '#') 1
                else 0
            } else 0
        }
    }

}

fun day3partTwo(input: List<String>) {
    val rows = input.lastIndex
    val cols = input[0].lastIndex
    val ans = input.dropLast(1).mapIndexed { row, data ->
        data.dropLast(1).mapIndexed { col, ch ->
            val maxSize = min(rows - row, cols - col)
            if (ch == '#') {
                val square = (1..maxSize).sumOf { size -> pointAndSizeAllTrees(row, col, size, input) }
                val offAxis = calculateRotations(row, col, rows, cols, input)
                square + offAxis
            } else 0

        }.sum()
    }.sum()
    println(ans)
}
