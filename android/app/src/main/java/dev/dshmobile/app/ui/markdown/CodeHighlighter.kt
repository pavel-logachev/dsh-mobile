package dev.dshmobile.app.ui.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

internal data class CodePalette(
    val base: Color,
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val type: Color,
    val diffAdd: Color,
    val diffRemove: Color,
)

internal val DarkCodePalette = CodePalette(
    base = Color(0xFFE6E6EB),
    keyword = Color(0xFFC792EA),
    string = Color(0xFF7FD99A),
    comment = Color(0xFF7E7E88),
    number = Color(0xFFE8B772),
    type = Color(0xFF7FB8F5),
    diffAdd = Color(0xFF5AD492),
    diffRemove = Color(0xFFFF7B72),
)

internal val LightCodePalette = CodePalette(
    base = Color(0xFF18181D),
    keyword = Color(0xFF7C3AED),
    string = Color(0xFF157A4B),
    comment = Color(0xFF6B6B76),
    number = Color(0xFF9A5B00),
    type = Color(0xFF0E60B5),
    diffAdd = Color(0xFF157A4B),
    diffRemove = Color(0xFFC0362C),
)

private val COMMON_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "data", "sealed", "enum", "override",
    "private", "public", "protected", "internal", "open", "abstract", "suspend", "inline", "companion",
    "return", "if", "else", "when", "for", "while", "do", "break", "continue", "try", "catch", "finally",
    "throw", "import", "package", "null", "true", "false", "this", "super", "is", "in", "as", "by", "init",
    "function", "const", "let", "async", "await", "export", "default", "from", "type", "extends", "implements",
    "new", "typeof", "void", "undefined", "switch", "case", "def", "elif", "lambda", "with", "yield", "pass",
    "None", "True", "False", "and", "or", "not", "fn", "mut", "pub", "struct", "impl", "trait", "match",
    "use", "mod", "crate", "ref", "move", "where", "SELECT", "FROM", "WHERE", "INSERT", "INTO", "UPDATE",
    "DELETE", "CREATE", "TABLE", "INDEX", "JOIN", "LEFT", "INNER", "ON", "GROUP", "ORDER", "BY", "LIMIT",
    "select", "from", "where", "insert", "into", "update", "delete", "create", "table", "join", "limit",
)

private val BASH_KEYWORDS = setOf(
    "if", "then", "else", "elif", "fi", "for", "in", "do", "done", "while", "case", "esac", "function",
    "export", "local", "readonly", "return", "exit", "echo", "cd", "git", "npm", "npx", "node", "python",
    "cargo", "adb", "curl", "sudo", "chmod", "mkdir", "rm", "cp", "mv",
)

/**
 * Lightweight, allocation-bounded syntax highlighter (zero dependencies, linear single pass).
 * Keeps large snippets fast on mobile by skipping highlighting past 16 KB.
 */
internal fun highlightCode(code: String, language: String, palette: CodePalette): AnnotatedString {
    if (code.isEmpty() || code.length > 16_384) return AnnotatedString(code)
    val lang = language.trim().lowercase()
    if (lang == "diff" || lang == "patch") return highlightDiff(code, palette)
    val hashComments = lang in setOf("py", "python", "sh", "bash", "zsh", "shell", "yaml", "yml", "toml", "ps1", "powershell")
    val slashComments = !hashComments || lang in setOf("c", "cpp", "rs", "rust", "kt", "kotlin", "java", "js", "ts", "tsx", "jsx", "go", "swift", "jsonc")
    val keywords = if (lang in setOf("sh", "bash", "zsh", "shell")) BASH_KEYWORDS else COMMON_KEYWORDS

    return buildAnnotatedString {
        append(code)
        var i = 0
        val n = code.length
        while (i < n) {
            val c = code[i]
            // Line comments: // or #
            if ((slashComments && c == '/' && i + 1 < n && code[i + 1] == '/') || (hashComments && c == '#')) {
                val start = i
                while (i < n && code[i] != '\n') i++
                addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), start, i)
                continue
            }
            // Block comments: /* ... */
            if (slashComments && c == '/' && i + 1 < n && code[i + 1] == '*') {
                val start = i
                i += 2
                while (i + 1 < n && !(code[i] == '*' && code[i + 1] == '/')) i++
                i = if (i + 1 < n) i + 2 else n
                addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), start, i)
                continue
            }
            // Strings: "...", '...', `...`
            if (c == '"' || c == '\'' || c == '`') {
                val start = i
                val quote = c
                i++
                while (i < n && code[i] != quote && code[i] != '\n') {
                    if (code[i] == '\\' && i + 1 < n) i += 2 else i++
                }
                if (i < n && code[i] == quote) i++
                addStyle(SpanStyle(color = palette.string), start, i)
                continue
            }
            // Annotations: @Composable, @OptIn
            if (c == '@' && i + 1 < n && code[i + 1].isLetter()) {
                val start = i
                i++
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                addStyle(SpanStyle(color = palette.type), start, i)
                continue
            }
            // Numbers
            if (c.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit() && code[i - 1] != '_')) {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '.' || code[i] == '_')) i++
                addStyle(SpanStyle(color = palette.number), start, i)
                continue
            }
            // Identifiers, keywords, PascalCase types
            if (c.isLetter() || c == '_') {
                val start = i
                while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                val word = code.substring(start, i)
                when {
                    word in keywords -> addStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium), start, i)
                    word.length >= 2 && word[0].isUpperCase() && word.any { it.isLowerCase() } ->
                        addStyle(SpanStyle(color = palette.type), start, i)
                }
                continue
            }
            i++
        }
    }
}

private fun highlightDiff(code: String, palette: CodePalette): AnnotatedString = buildAnnotatedString {
    append(code)
    var pos = 0
    for (line in code.split('\n')) {
        val end = pos + line.length
        when {
            line.startsWith("+++") || line.startsWith("---") || line.startsWith("@@") ->
                addStyle(SpanStyle(color = palette.type, fontWeight = FontWeight.Medium), pos, end)
            line.startsWith("+") ->
                addStyle(SpanStyle(color = palette.diffAdd, background = palette.diffAdd.copy(alpha = 0.12f)), pos, end)
            line.startsWith("-") ->
                addStyle(SpanStyle(color = palette.diffRemove, background = palette.diffRemove.copy(alpha = 0.12f)), pos, end)
        }
        pos = end + 1
    }
}
