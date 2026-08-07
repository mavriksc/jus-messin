package org.mavriksc.messin.advent.twentyfive

import org.mavriksc.messin.random.readFile

fun main() {
    val sampleOrInput = "input"
    val input = "advent/TwentyFive/${sampleOrInput}12.txt".readFile()
    day12partOne(input)
    day12partTwo(input)
}

private data class Day12Placement(
    val rows: LongArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Day12Placement

        return rows.contentEquals(other.rows)
    }

    override fun hashCode(): Int {
        return rows.contentHashCode()
    }
}

fun day12partOne(input: List<String>) {
    val lines = input.filter(String::isNotBlank)
    val shapes = ArrayList<Set<Pair<Int, Int>>>()
    var index = 0

    while (index < lines.size && lines[index].endsWith(":")) {
        index++
        shapes.add(buildSet<Pair<Int, Int>> {
            repeat(3) { y ->
                lines[index + y].forEachIndexed { x, value ->
                    if (value == '#') add(x to y)
                }
            }
        })
        index += 3
    }

    fun orientations(shape: Set<Pair<Int, Int>>): List<Set<Pair<Int, Int>>> {
        val result = linkedSetOf<Set<Pair<Int, Int>>>()
        for (flip in 0..1) {
            for (rotation in 0..3) {
                val transformed = shape.map { (originalX, originalY) ->
                    var x = if (flip == 0) originalX else -originalX
                    var y = originalY
                    repeat(rotation) {
                        val oldX = x
                        x = -y
                        y = oldX
                    }
                    x to y
                }
                val minX = transformed.minOf { it.first }
                val minY = transformed.minOf { it.second }
                result += transformed.map { (x, y) ->
                    (x - minX) to (y - minY)
                }.toSet()
            }
        }
        return result.toList()
    }

    val orientationSets = shapes.map(::orientations)
    val resultCache = HashMap<String, Boolean>()

    fun canFit(width: Int, height: Int, required: IntArray): Boolean {
        val cacheKey = "$width,$height:${required.joinToString(",")}"
        resultCache[cacheKey]?.let { return it }
        require(width <= 63) { "The bit-mask solver requires width <= 63" }

        val requiredArea = required.indices.sumOf { required[it] * shapes[it].size }
        if (requiredArea > width * height) return false.also { resultCache[cacheKey] = false }
        if (required.all { it == 0 }) return true.also { resultCache[cacheKey] = true }

        val placements = Array(shapes.size) { shapeIndex ->
            orientationSets[shapeIndex].flatMap { orientation ->
                val maxX = orientation.maxOf { it.first }
                val maxY = orientation.maxOf { it.second }
                (0 until height - maxY).flatMap { top ->
                    (0 until width - maxX).map { left ->
                        val rows = LongArray(height)
                        orientation.forEach { (x, y) ->
                            rows[top + y] = rows[top + y] or (1L shl (left + x))
                        }
                        Day12Placement(rows)
                    }
                }
            }
        }

        val occupied = LongArray(height)
        val remaining = required.copyOf()
        val firstAllowedPlacement = IntArray(shapes.size)
        val failed = HashSet<String>()

        fun compatible(placement: Day12Placement): Boolean =
            placement.rows.indices.all { row -> placement.rows[row] and occupied[row] == 0L }

        fun stateKey(): String = buildString {
            occupied.forEach { append(it).append(',') }
            append('|')
            remaining.forEach { append(it).append(',') }
            append('|')
            firstAllowedPlacement.forEach { append(it).append(',') }
        }

        fun search(): Boolean {
            if (remaining.all { it == 0 }) return true
            if (required.indices.sumOf { remaining[it] * shapes[it].size } >
                width * height - occupied.sumOf { it.countOneBits() }
            ) return false

            if (!failed.add(stateKey())) return false

            var selectedShape = -1
            var selectedCandidates = emptyList<Int>()
            var fewestCandidates = Int.MAX_VALUE

            for (shape in shapes.indices) {
                if (remaining[shape] == 0) continue
                val candidates = ArrayList<Int>()
                for (placementIndex in firstAllowedPlacement[shape] until placements[shape].size) {
                    if (compatible(placements[shape][placementIndex])) candidates += placementIndex
                }
                if (candidates.size < fewestCandidates) {
                    selectedShape = shape
                    selectedCandidates = candidates
                    fewestCandidates = candidates.size
                    if (fewestCandidates == 0) return false
                }
            }

            for (placementIndex in selectedCandidates) {
                val placement = placements[selectedShape][placementIndex]
                placement.rows.indices.forEach { row -> occupied[row] = occupied[row] or placement.rows[row] }
                remaining[selectedShape]--
                val oldFirst = firstAllowedPlacement[selectedShape]
                firstAllowedPlacement[selectedShape] = placementIndex + 1

                if (search()) return true

                firstAllowedPlacement[selectedShape] = oldFirst
                remaining[selectedShape]++
                placement.rows.indices.forEach { row -> occupied[row] = occupied[row] xor placement.rows[row] }
            }
            return false
        }

        val result = search()
        resultCache[cacheKey] = result
        return result
    }

    var answer = 0
    while (index < lines.size) {
        val match = Regex("(\\d+)x(\\d+):\\s*(.*)").matchEntire(lines[index])
            ?: error("Invalid region: ${lines[index]}")
        val width = match.groupValues[1].toInt()
        val height = match.groupValues[2].toInt()
        val required = match.groupValues[3].trim().split(Regex("\\s+")).map(String::toInt).toIntArray()
        if (canFit(width, height, required)) answer++
        index++
    }
    println(answer)
}

fun day12partTwo(input: List<String>) {}
