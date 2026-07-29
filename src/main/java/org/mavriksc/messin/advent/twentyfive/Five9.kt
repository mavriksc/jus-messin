package org.mavriksc.messin.advent.twentyfive

import org.mavriksc.messin.random.readFile
import kotlin.math.absoluteValue

fun main() {
    val sampleOrInput = "input"
val input = "advent/twentyfive/${sampleOrInput}9.txt".readFile()
    twentyFiveNinePartOne(input)
    twentyFiveNinePartTwo(input)
}

fun twentyFiveNinePartOne(input: List<String>) {
    val points = parsePoints(input)
    var maxRect: Pair<Pair<Long, Long>, Pair<Long, Long>>? = null
    var maxArea = 0L
    points.forEachIndexed { i, p1 ->
        points.drop(i + 1).forEach { p2 ->
            val area = getArea(p1, p2)
            if (area > maxArea) {
                maxArea = area
                maxRect = Pair(p1, p2)
            }
        }
    }
    println("Max area is $maxArea")
    maxRect?.let { println("Max rect points is $it") }
}

private fun parsePoints(input: List<String>): List<Pair<Long, Long>> = input.map {
    val row = it.split(",")
    Pair(row[0].toLong(), row[1].toLong())
}

fun twentyFiveNinePartTwo(input: List<String>) {
    val points = parsePoints(input)
    val path = points.toPath()

    val rects = points.flatMapIndexed { i, p1 ->
        points.drop(i + 1).map { p2 -> Pair(p1, p2) }
    }.sortedByDescending { getArea(it.first, it.second) }

    val biggestInside = rects.first { rect -> isContained(rect, path) }
    print(getArea(biggestInside.first, biggestInside.second))

}

private fun isContained(
    rect: Pair<Pair<Long, Long>, Pair<Long, Long>>,
    path: List<Pair<Pair<Long, Long>, Pair<Long, Long>>>
): Boolean {
    return rect.oppositeToAll().all { point -> pointInOrOnPolygon(point, path) } &&
            path.none { segment -> segmentPassesThroughInterior(segment, rect) }
}

private fun pointInOrOnPolygon(
    point: Pair<Long, Long>,
    path: List<Pair<Pair<Long, Long>, Pair<Long, Long>>>
): Boolean {
    if (path.any { segment -> pointOnSegment(point, segment) }) return true

    var inside = false
    path.forEach { (a, b) ->
        // The path is axis-aligned, so only vertical segments can cross a
        // horizontal ray extending right from the point.
        if (a.first == b.first && (a.second > point.second) != (b.second > point.second)) {
            if (a.first > point.first) inside = !inside
        }
    }
    return inside
}

private fun pointOnSegment(
    point: Pair<Long, Long>,
    segment: Pair<Pair<Long, Long>, Pair<Long, Long>>
): Boolean {
    val (a, b) = segment
    val cross = (b.first - a.first) * (point.second - a.second) -
            (b.second - a.second) * (point.first - a.first)

    return cross == 0L &&
            point.first in minOf(a.first, b.first)..maxOf(a.first, b.first) &&
            point.second in minOf(a.second, b.second)..maxOf(a.second, b.second)
}

private fun segmentPassesThroughInterior(
    segment: Pair<Pair<Long, Long>, Pair<Long, Long>>,
    rect: Pair<Pair<Long, Long>, Pair<Long, Long>>
): Boolean {
    val minX = minOf(rect.first.first, rect.second.first)
    val maxX = maxOf(rect.first.first, rect.second.first)
    val minY = minOf(rect.first.second, rect.second.second)
    val maxY = maxOf(rect.first.second, rect.second.second)
    val (a, b) = segment

    return when {
        a.second == b.second -> {
            val overlapsInteriorX =
                maxOf(minX, minOf(a.first, b.first)) < minOf(maxX, maxOf(a.first, b.first))
            a.second in (minY + 1)..<maxY && overlapsInteriorX
        }

        a.first == b.first -> {
            val overlapsInteriorY =
                maxOf(minY, minOf(a.second, b.second)) < minOf(maxY, maxOf(a.second, b.second))
            a.first in (minX + 1)..<maxX && overlapsInteriorY
        }

        else -> error("Expected an axis-aligned path")
    }
}

private fun getArea(p1: Pair<Long, Long>, p2: Pair<Long, Long>): Long =
    ((p1.first - p2.first).absoluteValue + 1) * ((p1.second - p2.second).absoluteValue + 1)


fun Pair<Pair<Long, Long>, Pair<Long, Long>>.oppositeToAll(): List<Pair<Long, Long>> {
    return listOf(
        this.first,
        Pair(this.second.first, this.first.second),
        this.second,
        Pair(this.first.first, this.second.second)
    )
}

fun List<Pair<Long, Long>>.toPath(): List<Pair<Pair<Long, Long>, Pair<Long, Long>>> =
    mapIndexed { i, p1 -> Pair(p1, this[(i + 1) % this.size]) }
