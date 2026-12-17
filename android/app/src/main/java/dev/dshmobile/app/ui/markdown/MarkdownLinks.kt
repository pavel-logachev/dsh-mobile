package dev.dshmobile.app.ui.markdown

import java.net.URI
import java.net.URLDecoder

/** Where one settled Markdown link destination should go on the phone. */
internal sealed interface MarkdownLinkTarget {
    data class External(val url: String) : MarkdownLinkTarget
    data class LocalFile(val path: String, val line: Int? = null) : MarkdownLinkTarget
    data object Ignored : MarkdownLinkTarget
}

private val explicitFilePath = Regex("^(?:[\\\\/]|\\.{1,2}[\\\\/]|[A-Za-z]:[\\\\/])")
private val schemePattern = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
private val colonSuffix = Regex(":(\\d+)(?::\\d+|-\\d+)?$")
private val lineFragment = Regex("^L(\\d+)(?:-L(\\d+))?$")
private val controls = Regex("[\\u0000-\\u001f\\u007f]")

private fun decodePath(value: String): String? = try {
    // URLDecoder treats '+' as a space; in a filesystem path it is a literal character.
    URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
} catch (_: IllegalArgumentException) { null }

private fun fragmentLine(value: String): Int? {
    val hash = value.indexOf('#')
    if (hash < 0) return null
    val match = lineFragment.matchEntire(value.substring(hash + 1)) ?: return null
    return match.groupValues[1].toIntOrNull()?.takeIf { it >= 1 }
}

/**
 * Classify a parsed Markdown link the way DSH's desktop Markdown reader does, but leave unsafe
 * protocols inert. Absolute/relative/rooted local paths become file links; HTTP(S) and mailto
 * stay external. A `#L24-L30` fragment or `:24-30` suffix is consumed as a line hint.
 */
internal fun parseMarkdownLink(raw: String): MarkdownLinkTarget {
    var value = raw.trim()
    while (value.length >= 2 && value.startsWith("<") && value.endsWith(">")) value = value.substring(1, value.length - 1).trim()
    if (value.isEmpty()) return MarkdownLinkTarget.Ignored
    val lower = value.lowercase()
    if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:")) return MarkdownLinkTarget.External(value)
    if (lower.startsWith("file:")) {
        val path = try { URI(value).path } catch (_: Exception) { null } ?: return MarkdownLinkTarget.Ignored
        val decoded = decodePath(path) ?: return MarkdownLinkTarget.Ignored
        val local = if (Regex("^/[A-Za-z]:").containsMatchIn(decoded)) decoded.substring(1) else decoded
        if (local.isEmpty() || controls.containsMatchIn(local)) return MarkdownLinkTarget.Ignored
        return MarkdownLinkTarget.LocalFile(local, fragmentLine(value))
    }
    if (schemePattern.containsMatchIn(value) && !explicitFilePath.containsMatchIn(value)) return MarkdownLinkTarget.Ignored
    val hash = value.indexOf('#')
    val destination = if (hash < 0) value else value.substring(0, hash)
    if (destination.contains('?')) return MarkdownLinkTarget.Ignored
    val decoded = decodePath(destination) ?: return MarkdownLinkTarget.Ignored
    if (decoded.isEmpty() || controls.containsMatchIn(decoded)) return MarkdownLinkTarget.Ignored
    if (!explicitFilePath.containsMatchIn(decoded) && schemePattern.containsMatchIn(decoded)) return MarkdownLinkTarget.Ignored
    var path = decoded
    var line = fragmentLine(value)
    if (hash < 0) {
        val suffix = colonSuffix.find(destination)
        if (suffix != null && suffix.value.length < path.length) {
            path = path.dropLast(suffix.value.length)
            line = suffix.groupValues[1].toIntOrNull() ?: line
        }
    }
    if (path.isEmpty()) return MarkdownLinkTarget.Ignored
    return MarkdownLinkTarget.LocalFile(path, line)
}
