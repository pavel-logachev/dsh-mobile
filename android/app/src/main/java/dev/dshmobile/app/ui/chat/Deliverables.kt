package dev.dshmobile.app.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.dshmobile.app.R
import dev.dshmobile.app.model.DeliverableContent
import dev.dshmobile.app.model.LocalFileContent
import dev.dshmobile.app.model.PresentedDeliverable
import dev.dshmobile.app.ui.MobileIcons
import dev.dshmobile.app.ui.MobileViewModel
import dev.dshmobile.app.ui.markdown.DarkCodePalette
import dev.dshmobile.app.ui.markdown.LightCodePalette
import dev.dshmobile.app.ui.markdown.MarkdownContent
import dev.dshmobile.app.ui.markdown.MarkdownLinkTarget
import dev.dshmobile.app.ui.markdown.highlightCode
import dev.dshmobile.app.ui.theme.IconSize
import dev.dshmobile.app.ui.theme.MonoFamily
import kotlinx.coroutines.launch

internal fun isMarkdownFile(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in setOf("md", "markdown", "mdown", "mkd")

internal fun codeLanguageFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "kt", "kts" -> "kotlin"
    "js", "mjs", "cjs", "jsx" -> "javascript"
    "ts", "tsx" -> "typescript"
    "py" -> "python"
    "json", "jsonc" -> "json"
    "yml", "yaml" -> "yaml"
    "sh", "bash", "zsh" -> "bash"
    "ps1" -> "powershell"
    "md", "markdown", "mdown", "mkd" -> "markdown"
    "diff", "patch" -> "diff"
    else -> name.substringAfterLast('.', "").lowercase()
}

/** Files published by the present tool for this Session, newest snapshot only. */
@Composable
internal fun PresentedFileList(items: List<PresentedDeliverable>, onOpen: (PresentedDeliverable) -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("presented_files"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(MobileIcons.File, null, Modifier.size(IconSize.Meta), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.mobile_presented_files_title), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items.forEach { file ->
            Surface(onClick = { onOpen(file) }, modifier = Modifier.fillMaxWidth().testTag("deliverable_${file.id}"),
                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(40.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(MobileIcons.File, null, Modifier.size(IconSize.Row), tint = MaterialTheme.colorScheme.onSurface) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        Text(file.description ?: fileKindLabel(file.name), Modifier.padding(top = 2.dp), maxLines = 2,
                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(MobileIcons.ChevronRight, stringResource(R.string.mobile_file_open), Modifier.size(IconSize.Meta), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun fileKindLabel(name: String): String = stringResource(when {
    isMarkdownFile(name) -> R.string.mobile_file_kind_markdown
    else -> R.string.mobile_file_kind_text
})

@Composable
internal fun DeliverableOverlay(sessionId: String, deliverable: PresentedDeliverable, model: MobileViewModel,
    onOpenLink: ((String) -> Unit)? = null, onClose: () -> Unit) {
    var content by remember(deliverable.id) { mutableStateOf<DeliverableContent?>(null) }
    var failed by remember(deliverable.id) { mutableStateOf(false) }
    var retry by remember(deliverable.id) { mutableIntStateOf(0) }
    LaunchedEffect(deliverable.id, sessionId, retry) {
        content = null; failed = false
        try { content = model.loadDeliverable(sessionId, deliverable.id) }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    BackHandler(onBack = onClose)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val value = content
            if (value != null) DeliverableViewerContent(value, onOpenLink, onClose)
            else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("deliverable_close")) { Icon(MobileIcons.ChevronLeft, stringResource(R.string.mobile_back)) }
                    Text(deliverable.name, Modifier.weight(1f).padding(end = 16.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (failed) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.mobile_file_viewer_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { retry++ }, modifier = Modifier.testTag("deliverable_retry")) { Text(stringResource(R.string.mobile_retry_generic)) }
                    } else CircularProgressIndicator()
                }
            }
        }
    }
}

/** Reader for a local file followed from a settled Markdown link; content stays bounded by the host. */
@Composable
internal fun LocalFileOverlay(sessionId: String, link: MarkdownLinkTarget.LocalFile, model: MobileViewModel,
    onOpenLink: ((String) -> Unit)? = null, onClose: () -> Unit) {
    var content by remember(sessionId, link.path) { mutableStateOf<LocalFileContent?>(null) }
    var failed by remember(sessionId, link.path) { mutableStateOf(false) }
    var retry by remember(sessionId, link.path) { mutableIntStateOf(0) }
    LaunchedEffect(sessionId, link.path, retry) {
        content = null; failed = false
        try { content = model.loadLocalFile(sessionId, link.path) }
        catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    BackHandler(onBack = onClose)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val value = content
            if (value != null) DeliverableViewerContent(DeliverableContent(
                id = "local:${link.path}", name = value.name, text = value.text, lines = value.lines, eof = value.eof, bytes = value.bytes,
            ), onOpenLink, onClose)
            else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("deliverable_close")) { Icon(MobileIcons.ChevronLeft, stringResource(R.string.mobile_back)) }
                    Text(link.path.substringAfterLast('/').substringAfterLast('\\').ifBlank { stringResource(R.string.mobile_file_generic) },
                        Modifier.weight(1f).padding(end = 16.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (failed) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.mobile_file_viewer_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { retry++ }, modifier = Modifier.testTag("deliverable_retry")) { Text(stringResource(R.string.mobile_retry_generic)) }
                    } else CircularProgressIndicator()
                }
            }
        }
    }
}

@Composable
internal fun DeliverableViewerContent(content: DeliverableContent, onOpenLink: ((String) -> Unit)? = null, onClose: () -> Unit) {
    val markdown = isMarkdownFile(content.name)
    var showMarkdown by remember(content.id) { mutableStateOf(markdown) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val onCopy: (String) -> Unit = { text -> scope.launch { clipboard.setClipEntry(ClipEntry(android.content.ClipData.newPlainText("DSH", text))) } }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("deliverable_close")) { Icon(MobileIcons.ChevronLeft, stringResource(R.string.mobile_back)) }
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(content.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.mobile_file_viewer_lines, content.lines), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (markdown) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = showMarkdown, onClick = { showMarkdown = true }, label = { Text(stringResource(R.string.mobile_file_viewer_markdown)) },
                modifier = Modifier.testTag("file_viewer_markdown"))
            FilterChip(selected = !showMarkdown, onClick = { showMarkdown = false }, label = { Text(stringResource(R.string.mobile_file_viewer_code)) },
                modifier = Modifier.testTag("file_viewer_code"))
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
        if (!content.eof) Text(stringResource(R.string.mobile_file_viewer_partial), Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 8.dp).testTag("file_viewer_partial"), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (markdown && showMarkdown) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("file_viewer_markdown_body")) {
            MarkdownContent(content.text, onCopy, onOpenLink = onOpenLink)
        } else CodeFileContent(content.text, content.name, Modifier.fillMaxSize().weight(1f))
    }
}

@Composable
internal fun CodeFileContent(text: String, name: String, modifier: Modifier = Modifier) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val palette = if (isDark) DarkCodePalette else LightCodePalette
    val code = remember(text, name, isDark) { numberedCode(text, codeLanguageFor(name), palette) }
    Box(modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp).testTag("file_viewer_code_body")) {
        SelectionContainer { Text(code, style = MaterialTheme.typography.bodySmall, fontFamily = MonoFamily, softWrap = false, color = palette.base) }
    }
}

private fun numberedCode(text: String, language: String, palette: dev.dshmobile.app.ui.markdown.CodePalette): AnnotatedString {
    val highlighted = highlightCode(text, language, palette)
    val lines = text.split('\n')
    val width = maxOf(1, lines.size.toString().length)
    return buildAnnotatedString {
        var offset = 0
        for ((index, line) in lines.withIndex()) {
            withStyle(SpanStyle(color = palette.comment)) { append((index + 1).toString().padStart(width, ' ')) }
            append("  ")
            append(highlighted.subSequence(offset, offset + line.length))
            offset += line.length
            if (index != lines.lastIndex) { append("\n"); offset++ }
        }
    }
}
