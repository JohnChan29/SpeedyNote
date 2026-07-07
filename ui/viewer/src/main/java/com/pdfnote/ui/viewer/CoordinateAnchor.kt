package com.pdfnote.ui.viewer

import com.pdfnote.annotations.Point

object CoordinateAnchor {

    data class PageGeometry(
        val pdfWidth: Float,
        val pdfHeight: Float,
        val renderWidth: Float,
        val renderHeight: Float,
        val scale: Float,
        val offsetX: Float,
        val offsetY: Float
    ) {
        fun pdfToScreen(pdfX: Float, pdfY: Float): Pair<Float, Float> {
            val screenX = pdfX * scale + offsetX
            val screenY = pdfY * scale + offsetY
            return screenX to screenY
        }

        fun screenToPdf(screenX: Float, screenY: Float): Pair<Float, Float> {
            val pdfX = (screenX - offsetX) / scale
            val pdfY = (screenY - offsetY) / scale
            return pdfX to pdfY
        }

        fun pointsToScreenPdf(points: List<Point>): Pair<List<Point>, List<Point>> {
            val screenPoints = points.map { p ->
                val (sx, sy) = pdfToScreen(p.x, p.y)
                Point(sx, sy, p.pressure)
            }
            val pdfPoints = points.map { p ->
                Point(p.x, p.y, p.pressure)
            }
            return screenPoints to pdfPoints
        }
    }

    fun computePageGeometry(
        pageWidth: Int,
        pageHeight: Int,
        viewWidth: Int,
        viewHeight: Int,
        currentScale: Float,
        currentOffsetX: Float,
        currentOffsetY: Float
    ): PageGeometry {
        val fitScale = minOf(
            viewWidth.toFloat() / pageWidth,
            viewHeight.toFloat() / pageHeight
        )
        val scale = fitScale * currentScale
        val offsetX = (viewWidth - pageWidth * scale) / 2 + currentOffsetX
        val offsetY = (viewHeight - pageHeight * scale) / 2 + currentOffsetY

        return PageGeometry(
            pdfWidth = pageWidth.toFloat(),
            pdfHeight = pageHeight.toFloat(),
            renderWidth = pageWidth * scale,
            renderHeight = pageHeight * scale,
            scale = scale,
            offsetX = offsetX,
            offsetY = offsetY
        )
    }

    fun screenPointsToPdf(
        screenPoints: List<Point>,
        geometry: PageGeometry
    ): List<Point> {
        return screenPoints.map { p ->
            val (pdfX, pdfY) = geometry.screenToPdf(p.x, p.y)
            Point(pdfX, pdfY, p.pressure)
        }
    }

    fun pdfPointsToScreen(
        pdfPoints: List<Point>,
        geometry: PageGeometry
    ): List<Point> {
        return pdfPoints.map { p ->
            val (screenX, screenY) = geometry.pdfToScreen(p.x, p.y)
            Point(screenX, screenY, p.pressure)
        }
    }
}
