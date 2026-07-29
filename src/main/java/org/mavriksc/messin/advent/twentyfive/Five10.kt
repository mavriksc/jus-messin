package org.mavriksc.messin.advent.twentyfive

import org.mavriksc.messin.random.readFile
import org.ojalgo.optimisation.ExpressionsBasedModel
import kotlin.math.roundToInt

fun main() {
    val sampleOrInput = "input"
    val input = "advent/twentyfive/${sampleOrInput}10.txt".readFile()
    day10partOne(input)
    day10partTwo(input)
}

fun day10partOne(input: List<String>) {
    val ans = input.sumOf {
        val (goal, buttons, _) = stringToTriplet(it)
        calcPushes(goal, buttons)
    }
    println(ans)
}

fun calcPushes(goal: String, buttons: List<List<Int>>): Int {
    // goal can be derived from even presses leave the light off and odd leave the light on
    // focus first on buttons that contain lights we want on
    // find a set of presses where the on lights are included an odd number of times and off even
    val goalBool = goal.drop(1).dropLast(1).map { it == '#' }
    val bits = 1 shl buttons.size
    return (0 until bits).sortedBy { it.countOneBits() }.first { mask ->
        val current = List(goalBool.size) { false }.toMutableList()
        val presses = buttons.filterIndexed { index, _ ->
            // if mask at position index is on include
            mask and (1 shl index) != 0
        }
        presses.forEach { button ->
            button.forEach { light ->
                current[light] = !current[light]
            }
        }
        // current and goal have same values in each position
        current == goalBool
    }.countOneBits()
}

fun day10partTwo(input: List<String>) {
    val ans = input.sumOf {
        val (_, buttons, joltage) = stringToTriplet(it)
        calcPushesPartTwo(buttons, joltage)
    }
    println(ans)
}

fun calcPushesPartTwo(
    buttons: List<List<Int>>,
    joltage: List<Int>
): Int {
    val model = ExpressionsBasedModel()
    val variables = buttons.indices.map { index ->
        model.addVariable("button$index").integer(true).lower(0)
    }

    variables.forEach { variable ->
        variable.weight(1)
    }

    joltage.indices.forEach { generator ->
        val constraint = model.addExpression("generator$generator")
            .level(joltage[generator].toBigDecimal())
        buttons.forEachIndexed { index, button ->
            if (generator in button) constraint.set(variables[index], 1)
        }
    }

    val result = model.minimise()
    return result.value.roundToInt()
}

fun stringToTriplet(input: String): Triple<String, List<List<Int>>, List<Int>> {
    val splits = input.split(" ")
    val buttons = splits.drop(1).dropLast(1)
        .map { button -> button.stripEndsAndSplitOn(",").map { it.toInt() } }
    val joltage = splits.last().stripEndsAndSplitOn(",").map { it.toInt() }
    return Triple(splits[0], buttons, joltage)
}

fun String.stripEndsAndSplitOn(delimiter: String): List<String> {
    return drop(1).dropLast(1).split(delimiter)
}
