package org.mavriksc.messin.collatz

fun main() {
    (1..100).forEach {
        val odd = it * 2 + 1
        val next = odd * 3 + 1
        println("${odd.toString().padStart(5, ' ')} : ${odd.toString(2).padStart(16, '0')} : ${odd.countOneBits()}")
        println("${next.toString().padStart(5, ' ')} : ${next.toString(2).padStart(16, '0')} : ${next.countOneBits()}")
    }
}