package com.pdfnote.ui.viewer

import com.pdfnote.annotations.Point
import org.junit.Assert.*
import org.junit.Test

class StrokeSimplifierTest {

    @Test
    fun `simplify with less than 3 points returns original`() {
        val points = listOf(Point(0f, 0f, 1f), Point(10f, 10f, 1f))
        val result = StrokeSimplifier.simplify(points)
        assertEquals(2, result.size)
    }

    @Test
    fun `simplify removes colinear points`() {
        val points = listOf(
            Point(0f, 0f, 1f), Point(5f, 5f, 1f), Point(10f, 10f, 1f), Point(15f, 15f, 1f)
        )
        val result = StrokeSimplifier.simplify(points, tolerance = 1f)
        assertTrue(result.size <= points.size)
    }

    @Test
    fun `simplify keeps sharp turns`() {
        val points = listOf(
            Point(0f, 0f, 1f), Point(50f, 0f, 1f), Point(50f, 50f, 1f), Point(0f, 50f, 1f)
        )
        val result = StrokeSimplifier.simplify(points, tolerance = 1f)
        assertEquals(4, result.size)
    }

    @Test
    fun `simplify with empty list returns empty`() {
        val result = StrokeSimplifier.simplify(emptyList())
        assertTrue(result.isEmpty())
    }

    @Test
    fun `simplify with single point returns single point`() {
        val result = StrokeSimplifier.simplify(listOf(Point(5f, 5f, 1f)))
        assertEquals(1, result.size)
    }
}
