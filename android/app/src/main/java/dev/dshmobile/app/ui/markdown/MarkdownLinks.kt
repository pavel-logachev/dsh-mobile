package dev.dshmobile.app.ui.markdown

private const val MAX_URL = 2_048
private val openableSchemes = listOf("https://", "http://", "mailto:")

/**
 * The only destinations a chat message may open: web pages and e-mail addresses. Everything else stays plain text,
 * including `javascript:`, `intent:`, `content:`, `file:`, app deep links and paths on the computer.
 * The scheme is lowercased because Android matches intent filters case-sensitively.
 */
internal fun externalLink(raw: String): String? {
    var value = raw.trim()
    if (value.length >= 2 && value.startsWith("<") && value.endsWith(">")) value = value.substring(1, value.length - 1).trim()
    // [label](https://host "Title"): the title is not part of the address.
    val space = value.indexOfFirst { it.isWhitespace() }
    if (space > 0 && value.substring(space).trim().let { it.length >= 2 && it.first() in "\"'(" && it.last() in "\"')" }) value = value.substring(0, space)
    if (value.length > MAX_URL || value.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
    val scheme = openableSchemes.firstOrNull { value.startsWith(it, ignoreCase = true) } ?: return null
    val rest = value.substring(scheme.length)
    if (rest.isEmpty() || rest.first() in "/?#") return null
    return scheme + rest
}

/** End of a bare web address starting at [start], without the punctuation that closes the sentence around it. */
internal fun bareUrlEnd(value: String, start: Int): Int {
    if (!value.startsWith("https://", start) && !value.startsWith("http://", start)) return -1
    if (start > 0 && value[start - 1].isLetterOrDigit()) return -1
    val body = value.indexOf("://", start) + 3
    var end = body
    var open = 0
    while (end < value.length && end - start < MAX_URL) {
        val char = value[end]
        if (char.isWhitespace() || char.isISOControl() || char in "<>\"`*|\\") break
        if (char == '(') open++
        if (char == ')' && --open < 0) break
        end++
    }
    while (end > body && value[end - 1] in ".,:;!?'»”…]") end--
    return if (end > body && value[body].isLetterOrDigit()) end else -1
}
