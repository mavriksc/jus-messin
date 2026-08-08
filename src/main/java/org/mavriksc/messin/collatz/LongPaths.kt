package org.mavriksc.messin.collatz

private const val redColor = "\u001b[31m"
private const val greenColor = "\u001b[32m"
private const val yellowColor = "\u001b[33m"
private const val blueColor = "\u001b[34m"
private const val magentaColor = "\u001b[35m"
private const val cyanColor = "\u001b[36m"
private const val resetColor = "\u001b[0m"

private val consoleColors = mapOf(
    '0' to greenColor,
    '1' to redColor,
    '2' to yellowColor,
    '3' to blueColor,
    '4' to magentaColor,
    '5' to cyanColor,
)

// 27 : 00000000000000011011
//703 : 00000000001010111111
// add a step where we print before adding 1
fun main() {
    val initialValue = "11010110010110001".toULong(2)
    val values = buildList {
        var value = initialValue
        add(value)
        while (value != 1uL) {
            if (value % 2uL == 0uL) {
                value = value shr 1
                add(value)
            } else {
                val originalValue = value
                value = value shl 1
                add(value)
                value += originalValue
                add(value)
                value += 1uL
                add(value)
            }
        }
    }

    val largest = values.maxOrNull() ?: return
    val decimalWidth = largest.toString().length
    val radix = 2
    val radixWidth = largest.toString(radix).length

    values.forEach { value ->
        val coloredRadix = value.toColoredString(radix, radixWidth)
        println("${value.toString().padStart(decimalWidth, ' ')} : $coloredRadix : ${value.countOneBits()}")
    }
    println(values.size)
}

fun colorString(s: String, radix: Int): String {
    return buildString(s.length * 9 + resetColor.length) {
        s.forEach { place ->
            consoleColors[place]?.let(::append)
            append(place)
        }
        append(resetColor)
    }
}

fun ULong.toColoredString(radix: Int, padLength: Int): String {
    return colorString(this.toString(radix).padStart(padLength, '0'), radix)
}
