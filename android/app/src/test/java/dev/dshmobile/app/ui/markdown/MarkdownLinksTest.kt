package dev.dshmobile.app.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownLinksTest {
    private fun links(text: String) = parseInline(text).mapNotNull { it.link }

    @Test fun `only web and mail addresses can be opened`() {
        assertEquals("https://example.invalid/path?q=1#L2", externalLink("https://example.invalid/path?q=1#L2"))
        assertEquals("http://example.invalid", externalLink(" http://example.invalid "))
        assertEquals("mailto:test@example.invalid", externalLink("mailto:test@example.invalid"))
        assertEquals("Android matches the scheme case-sensitively", "https://Example.invalid/A", externalLink("HTTPS://Example.invalid/A"))
        assertEquals("https://example.invalid/a", externalLink("https://example.invalid/a \"Title\""))
        assertEquals("https://example.invalid/a", externalLink("<https://example.invalid/a>"))
    }

    @Test fun `script, app, content and file destinations stay inert`() {
        listOf("javascript:alert(1)", "JavaScript:alert(1)", "intent://scan/#Intent;scheme=zxing;end", "content://dev.dshmobile.app/x", "file:///sdcard/x",
            "FILE:///C:/x", "data:text/html,x", "tel:123", "market://details?id=x", "dsh://pair", "C:/docs/README.md", "\\\\server\\share\\x", "//server/x", "../README.md",
            "docs/README.md", "#heading", "", "https://", "https:///x", "https://a b", "https://a\u0000b", "https://host\\@evil.invalid", " \njavascript:https://example.invalid",
            "https://example.invalid/" + "a".repeat(3_000)).forEach { assertNull("Must not open: $it", externalLink(it)) }
    }

    @Test fun `link destinations keep balanced parentheses, angle brackets and titles`() {
        assertEquals(listOf("https://example.invalid/A_(b)"), links("See [Guide](https://example.invalid/A_(b)) now"))
        assertEquals("See Guide now", parseInline("See [Guide](https://example.invalid/A_(b)) now").joinToString("") { it.text })
        assertEquals(listOf("https://example.invalid/a b"), links("[Guide](<https://example.invalid/a b>)"))
        assertEquals("C:/docs/My Guide (v2).md#L24", links("See [Guide](<C:/docs/My Guide (v2).md#L24>) now").single())
        assertEquals("https://example.invalid/a \"Title\"", links("[Guide](https://example.invalid/a \"Title\")").single())
    }

    @Test fun `bare web addresses are links without the sentence punctuation`() {
        assertEquals(listOf("https://example.invalid/a?b=c"), links("Open https://example.invalid/a?b=c."))
        assertEquals(listOf("https://example.invalid/x"), links("(see https://example.invalid/x)"))
        assertEquals(listOf("https://example.invalid/A_(b)"), links("https://example.invalid/A_(b), then"))
        assertEquals(listOf("http://example.invalid"), links("**http://example.invalid**"))
        assertEquals(emptyList<String>(), links("`https://example.invalid` and xhttps://example.invalid and https:// and http"))
        val text = "Open https://example.invalid/a, then http://example.invalid/b!"
        assertEquals("The visible text is unchanged", text, parseInline(text).joinToString("") { it.text })
    }

    @Test(timeout = 4_000) fun `hostile link text stays bounded`() {
        listOf("[x](", "[x]((", "http://", "http://(", "[x](<", "https://a(").forEach { part ->
            val text = part.repeat(16_000 / part.length)
            assertTrue(parseInline(text).joinToString("") { it.text }.isNotEmpty())
        }
    }
}
