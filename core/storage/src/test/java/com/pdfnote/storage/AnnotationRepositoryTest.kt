package com.pdfnote.storage

import com.pdfnote.storage.repository.AnnotationRepository
import org.junit.Assert.*
import org.junit.Test

class AnnotationRepositoryTest {

    @Test
    fun `pointsToJson and pointsFromJson are inverse`() {
        val repo = AnnotationRepository(null)
        val points = listOf(
            floatArrayOf(100f, 200f, 0.5f),
            floatArrayOf(300f, 400f, 0.8f)
        )
        val json = repo.pointsToJson(points)
        val parsed = repo.pointsFromJson(json)
        assertEquals(2, parsed.size)
        assertEquals(100f, parsed[0][0], 0.01f)
        assertEquals(200f, parsed[0][1], 0.01f)
        assertEquals(0.5f, parsed[0][2], 0.01f)
        assertEquals(300f, parsed[1][0], 0.01f)
    }

    @Test
    fun `pointsFromJson handles empty array`() {
        val repo = AnnotationRepository(null)
        val parsed = repo.pointsFromJson("[]")
        assertTrue(parsed.isEmpty())
    }

    @Test
    fun `pointsFromJson handles invalid JSON gracefully`() {
        val repo = AnnotationRepository(null)
        val parsed = repo.pointsFromJson("not json")
        assertTrue(parsed.isEmpty())
    }

    @Test
    fun `pointsToJson handles empty list`() {
        val repo = AnnotationRepository(null)
        val json = repo.pointsToJson(emptyList())
        assertEquals("[]", json)
    }
}
