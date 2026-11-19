package com.pawar47.scanly.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxXmlTest {
    @Test
    fun escapesTextAndPreservesPageBoundaries() {
        val xml = DocxXml.documentXml("A & B", listOf("First <line>", "Second page"))
        assertTrue(xml.contains("A &amp; B"))
        assertTrue(xml.contains("First &lt;line&gt;"))
        assertTrue(xml.contains("Second page"))
        assertEquals(1, Regex("w:type=\\\"page\\\"").findAll(xml).count())
    }
}
