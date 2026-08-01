package org.mavriksc.messin.collatz

private const val redColor = "\u001b[31m"
private const val greenColor = "\u001b[32m"
private const val resetColor = "\u001b[0m"

// 27 : 00000000000000011011
//703 : 00000000001010111111
// add a step where we print before adding 1
fun main() {
    var start = 0b0000000000000000010000000000000000100001.toULong()
    while (start != 1uL) {
        val coloredBin = colorString(start.toString(2).padStart(40, '0'))
        println("${start.toString().padStart(15, ' ')} : $coloredBin : ${start.countOneBits()}")
        if (start % 2uL == 0uL) {
            start /= 2uL
        } else {
            start *=  3uL
            val threeXColored = colorString(start.toString(2).padStart(40, '0'))
            println("${start.toString().padStart(15, ' ')} : $threeXColored : ${start.countOneBits()}")
            start += 1uL
        }
    }
}

fun colorString(s: String): String {
    return buildString(s.length * 9 + resetColor.length) {
        s.forEach { bit ->
            when (bit) {
                '0' -> append(greenColor)
                '1' -> append(redColor)
            }
            append(bit)
        }
        append(resetColor)
    }
}
