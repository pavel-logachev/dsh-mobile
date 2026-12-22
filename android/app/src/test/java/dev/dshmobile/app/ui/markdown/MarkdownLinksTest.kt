package dev.dshmobile.app.ui.markdown

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownLinksTest {
    @Test fun `absolute and relative paths become local file links`() {
        assertEquals(MarkdownLinkTarget.LocalFile("C:/docs/README.md"), parseMarkdownLink("C:/docs/README.md"))
        assertEquals(MarkdownLinkTarget.LocalFile("C:/docs/My Guide.md", 24), parseMarkdownLink("C:/docs/My Guide.md#L24-L30"))
        assertEquals(MarkdownLinkTarget.LocalFile("C:/docs/My Guide.md", 24), parseMarkdownLink("<C:/docs/My Guide.md:24>"))
        assertEquals(MarkdownLinkTarget.LocalFile("docs/README.md"), parseMarkdownLink("docs/README.md"))
        assertEquals(MarkdownLinkTarget.LocalFile("/tmp/My Doc.md"), parseMarkdownLink("/tmp/My%20Doc.md"))
        assertEquals(MarkdownLinkTarget.LocalFile("/tmp/a+b.md"), parseMarkdownLink("/tmp/a+b.md"))
    }

    @Test fun `http mailto and unsafe schemes are classified safely`() {
        assertEquals(MarkdownLinkTarget.External("https://example.invalid/path#L2"), parseMarkdownLink("https://example.invalid/path#L2"))
        assertEquals(MarkdownLinkTarget.External("mailto:test@example.invalid"), parseMarkdownLink("mailto:test@example.invalid"))
        assertEquals(MarkdownLinkTarget.Ignored, parseMarkdownLink("javascript:alert(1)"))
        assertEquals(MarkdownLinkTarget.Ignored, parseMarkdownLink("#heading"))
        assertEquals(MarkdownLinkTarget.Ignored, parseMarkdownLink("relative?query=1"))
        assertEquals(MarkdownLinkTarget.Ignored, parseMarkdownLink("bad\u0000path"))
    }
}
