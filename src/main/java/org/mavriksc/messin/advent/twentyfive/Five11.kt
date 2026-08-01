package org.mavriksc.messin.advent.twentyfive

import org.mavriksc.messin.random.readFile

fun main() {
    val sampleOrInput = "input"
    val input = "advent/twentyfive/${sampleOrInput}11.txt".readFile()
    //day11partOne(input)
    day11partTwo(input)
}

fun day11partOne(input: List<String>) {
    val nodes = buildNodes(input)
    val root = nodes.first { it.name == "you" }
    root.attachChildren(nodes)
    //root.print()
    println(root.enumeratePathsToOutput())
}

fun day11partTwo(input: List<String>) {
    val nodes = buildNodes(input)
    val nodesByName = nodes.associateBy { it.name }
    val server = nodesByName.getValue("svr")
    val fft = nodesByName.getValue("fft")
    val dac = nodesByName.getValue("dac")
    val out = nodesByName.getValue("out")

    // is there a route from fft to dac? then calc that path for sub graphs
    // else calc another path. can't be both or there would be a cycle
    val fftToDAC = fft.buildSubGraph(nodesByName, dac, server)
    val route = if (fftToDAC != 0L) {
        val serverToFFT = server.buildSubGraph(nodesByName, fft, dac)
        val dacToOut = dac.buildSubGraph(nodesByName, out, server)
        serverToFFT * fftToDAC * dacToOut
    } else {
        val serverToDAC = server.buildSubGraph(nodesByName, dac, fft)
        val dacToFFT = dac.buildSubGraph(nodesByName, fft, server)
        val fftToOut = fft.buildSubGraph(nodesByName, out, server)
        serverToDAC * dacToFFT * fftToOut
    }
    println(route)
}


fun buildNodes(input: List<String>): List<Day11Node> {
    return input.map { line ->
        val splits = line.split(":")
        Day11Node(splits[0], splits[1].trim().split(" ").map { it.trim() })
    } + Day11Node("out", emptyList())
}


data class Day11Node(val name: String, val outputsNames: List<String>) {
    val outputs = mutableSetOf<Day11Node>()
    fun attachChildren(nodes: List<Day11Node>) {
        outputsNames.forEach { name ->
            val node = nodes.first { it.name == name }
            node.attachChildren(nodes)
            connectOutput(node)
        }
    }

    private fun connectOutput(node: Day11Node) {
        if (outputsNames.contains(node.name)) {
            outputs.add(node)
        } else error("Node ${node.name} not found in outputsNames")
    }

    fun print(level: Int = 0) {
        println(this.name.padStart(level * 4, ' '))
        this.outputs.forEach { it.print(level + 1) }
    }

    fun enumeratePathsToOutput(): Long {
        return if (name == "out") 1L else outputs.sumOf { it.enumeratePathsToOutput() }
    }

    fun buildSubGraph(
        nodes: Map<String, Day11Node>,
        target: Day11Node,
        skip: Day11Node,
        memo: MutableMap<String, Long> = mutableMapOf()
    ): Long {
        if (name == skip.name) return 0L
        if (name == target.name) return 1L

        return memo.getOrPut(name) {
            outputsNames.sumOf { outputName ->
                nodes.getValue(outputName).buildSubGraph(nodes, target, skip, memo)
            }
        }
    }
}
