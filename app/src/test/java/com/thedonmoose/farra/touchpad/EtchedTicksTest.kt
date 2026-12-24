package com.thedonmoose.farra.touchpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EtchedTicksTest {
    @Test
    fun ticksStayInsideTheWell() {
        val lines = etchedTickLines(left = 10f, top = 20f, right = 410f, bottom = 320f, density = 2f)
        assertTrue(lines.isNotEmpty())
        assertEquals(0, lines.size % 4)
        for (i in lines.indices step 2) {
            assertTrue(lines[i] in 10f..410f)
            assertTrue(lines[i + 1] in 20f..320f)
        }
    }

    @Test
    fun everyFifthTickIsMajor() {
        val lines = etchedTickLines(left = 0f, top = 0f, right = 200f, bottom = 40f, density = 1f)
        val lengths = (0 until 11).map { lines[it * 4 + 3] - lines[it * 4 + 1] }
        assertEquals(listOf(8f, 4f, 4f, 4f, 4f, 8f, 4f, 4f, 4f, 4f, 8f), lengths)
    }

    @Test
    fun wellSmallerThanMarginsHasNoTicks() {
        assertEquals(0, etchedTickLines(0f, 0f, 20f, 20f, density = 1f).size)
    }
}
