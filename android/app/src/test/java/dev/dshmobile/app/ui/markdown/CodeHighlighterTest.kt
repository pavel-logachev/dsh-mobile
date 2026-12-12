package dev.dshmobile.app.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeHighlighterTest {
    @Test
    fun highlightsKotlinKeywordsStringsAndComments() {
        val code = """
            // Check reconnect
            fun start(name: String = "demo"): Int = 42
        """.trimIndent()
        val result = highlightCode(code, "kotlin", DarkCodePalette)
        assertEquals(code, result.text)
        assertTrue(result.spanStyles.any { it.item.color == DarkCodePalette.comment })
        assertTrue(result.spanStyles.any { it.item.color == DarkCodePalette.keyword })
        assertTrue(result.spanStyles.any { it.item.color == DarkCodePalette.string })
        assertTrue(result.spanStyles.any { it.item.color == DarkCodePalette.number })
        assertTrue(result.spanStyles.any { it.item.color == DarkCodePalette.type })
    }

    @Test
    fun highlightsDiffLines() {
        val diff = "@@ -1,2 +1,2 @@\n-oldLine()\n+newLine()"
        val result = highlightCode(diff, "diff", LightCodePalette)
        assertEquals(diff, result.text)
        assertTrue(result.spanStyles.any { it.item.color == LightCodePalette.diffAdd })
        assertTrue(result.spanStyles.any { it.item.color == LightCodePalette.diffRemove })
    }

    @Test
    fun boundsLargeSnippetsWithoutCrash() {
        val huge = "val x = 1\n".repeat(3_000)
        val result = highlightCode(huge, "kotlin", DarkCodePalette)
        assertEquals(huge, result.text)
        assertTrue(result.spanStyles.isEmpty())
    }
}
