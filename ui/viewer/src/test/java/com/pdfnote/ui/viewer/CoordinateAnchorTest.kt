package com.pdfnote.ui.viewer

import org.junit.Assert.*
import org.junit.Test

class CoordinateAnchorTest {

    @Test
    fun `pdfToScreen and screenToPdf are inverse`() {
        val geo = CoordinateAnchor.PageGeometry(
            pdfWidth = 595f, pdfHeight = 842f,
            renderWidth = 595f, renderHeight = 842f,
            scale = 1.0f, offsetX = 100f, offsetY = 50f
        )
        val pdfX = 200f; val pdfY = 300f
        val (screenX, screenY) = geo.pdfToScreen(pdfX, pdfY)
        val (backX, backY) = geo.screenToPdf(screenX, screenY)
        assertEquals(pdfX, backX, 0.01f)
        assertEquals(pdfY, backY, 0.01f)
    }

    @Test
    fun `screenPointsToPdf converts all points`() {
        val geo = CoordinateAnchor.PageGeometry(595f, 842f, 595f, 842f, 2.0f, 0f, 0f)
        val screenPoints = listOf(
            com.pdfnote.annotations.Point(100f, 200f, 0.5f),
            com.pdfnote.annotations.Point(300f, 400f, 0.8f)
        )
        val pdfPoints = CoordinateAnchor.screenPointsToPdf(screenPoints, geo)
        assertEquals(2, pdfPoints.size)
        assertEquals(50f, pdfPoints[0].x, 0.01f)
        assertEquals(100f, pdfPoints[0].y, 0.01f)
    }

    @Test
    fun `computePageGeometry with zero scale returns zero`() {
        val geo = CoordinateAnchor.computePageGeometry(1000, 1000, 500, 500, 0f, 0f, 0)
        assertEquals(0f, geo.scale, 0.01f)
    }

    @Test
    fun `computePageGeometry centers page in view`() {
        val geo = CoordinateAnchor.computePageGeometry(595, 842, 1000, 1000, 1.0f, 0f, 0)
        assertTrue(geo.offsetX > 0)
        assertTrue(geo.offsetY > 0)
    }
}
