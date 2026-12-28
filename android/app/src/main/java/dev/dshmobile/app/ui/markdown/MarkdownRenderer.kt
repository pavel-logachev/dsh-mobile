package dev.dshmobile.app.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import dev.dshmobile.app.ui.theme.MonoFamily
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.dshmobile.app.R
import dev.dshmobile.app.ui.MobileIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Linear parse cost at this size is a few milliseconds on desktop JVM; larger texts parse off the main thread. */
private const val SYNC_PARSE_LIMIT = 8_192

@Composable
internal fun MarkdownContent(text: String, onCopy: (String) -> Unit, modifier: Modifier = Modifier, selectable: Boolean = true,
    onOpenLink: ((String) -> Unit)? = null, onLinkLongPress: () -> Unit = {}) {
    // Short messages parse synchronously (the parser is linear), so the first frame is never empty.
    // Long messages show the last completed result, or plain selectable text on first composition,
    // while a background parse runs; streaming updates cancel obsolete background parses.
    val immediate = remember(text) { if (text.length <= SYNC_PARSE_LIMIT) parseMarkdown(text) else null }
    // produceState keeps its value across key changes, so a growing streamed message keeps
    // showing its latest completed document instead of flashing plain text.
    val latest by produceState<MarkdownDocument?>(null, text) {
        value = immediate ?: withContext(Dispatchers.Default) { parseMarkdown(text) }
    }
    val document = immediate ?: latest
    if (document == null) {
        OptionalSelection(selectable, modifier.fillMaxWidth()) { Text(text, style = MaterialTheme.typography.bodyLarge) }
        return
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        document.blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> OptionalSelection(selectable) {
                    InlineText(block.text, onOpenLink, onLinkLongPress, modifier = Modifier.padding(top = 8.dp).semantics { heading() }, style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        else -> MaterialTheme.typography.titleMedium
                    })
                }
                is MarkdownBlock.Paragraph -> OptionalSelection(selectable) { InlineText(block.text, onOpenLink, onLinkLongPress, style = MaterialTheme.typography.bodyLarge) }
                is MarkdownBlock.ListEntry -> Row(Modifier.padding(start = if (block.depth == 1) 20.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(block.marker, Modifier.widthIn(min = 16.dp), style = MaterialTheme.typography.bodyLarge)
                    OptionalSelection(selectable, Modifier.weight(1f)) { InlineText(block.text, onOpenLink, onLinkLongPress, style = MaterialTheme.typography.bodyLarge) }
                }
                is MarkdownBlock.Quote -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.width(2.5.dp).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.outline))
                    OptionalSelection(selectable, Modifier.weight(1f).padding(vertical = 2.dp)) { InlineText(block.text, onOpenLink, onLinkLongPress, style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontStyle = FontStyle.Italic) }
                }
                MarkdownBlock.Rule -> HorizontalDivider(Modifier.padding(vertical = 8.dp))
                is MarkdownBlock.Code -> CodeBlock(block, onCopy, selectable)
                is MarkdownBlock.Table -> MarkdownTable(block, selectable, onOpenLink, onLinkLongPress)
            }
        }
        if (document.truncated) Text(stringResource(R.string.mobile_markdown_limit), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Compose reacts anywhere in the rectangle around a wrapped link, so a tap must also land on the link itself. */
@Composable
private fun InlineText(text: String, onOpenLink: ((String) -> Unit)?, onLinkLongPress: () -> Unit, modifier: Modifier = Modifier, style: TextStyle,
    color: Color = Color.Unspecified, fontStyle: FontStyle? = null, fontFamily: FontFamily? = null, fontWeight: FontWeight? = null) {
    val touch = remember { LinkTouch() }
    val longPress by rememberUpdatedState(onLinkLongPress)
    val content = inlineText(text, touch, onOpenLink)
    Text(content, if (content.hasLinkAnnotations(0, content.length)) modifier.pointerInput(touch) { touch.track(this) { longPress() } } else modifier,
        style = style, color = color, fontStyle = fontStyle, fontFamily = fontFamily, fontWeight = fontWeight, onTextLayout = { touch.layout = it })
}

/** Only [externalLink] destinations are underlined and tappable; any other link reads as its label. */
@Composable
private fun inlineText(text: String, touch: LinkTouch, onOpenLink: ((String) -> Unit)?): AnnotatedString {
    val spans = remember(text) { parseInline(text) }
    val colors = MaterialTheme.colorScheme
    val open by rememberUpdatedState(onOpenLink)
    return remember(spans, colors) {
        buildAnnotatedString {
            spans.forEach { span ->
                val url = span.link?.let(::externalLink)
                val style = SpanStyle(
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    fontFamily = if (span.code) MonoFamily else null,
                    background = if (span.code) colors.surfaceContainerHigh else Color.Unspecified,
                    color = if (url != null || span.code) colors.onSurface else Color.Unspecified,
                    textDecoration = if (url != null) TextDecoration.Underline else null)
                if (url == null) withStyle(style) { append(span.text) }
                else {
                    val start = length; val end = start + span.text.length
                    withLink(LinkAnnotation.Clickable(url, TextLinkStyles(style)) { if (touch.isOn(start, end)) open?.invoke(url) }) { append(span.text) }
                }
            }
        }
    }
}

@Composable
private fun CodeBlock(block: MarkdownBlock.Code, onCopy: (String) -> Unit, selectable: Boolean) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val palette = if (isDark) DarkCodePalette else LightCodePalette
    val highlighted = remember(block.text, block.language, isDark) { highlightCode(block.text, block.language, palette) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(block.language.ifBlank { stringResource(R.string.mobile_code) }, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFamily, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = { onCopy(block.copyText) }) { Icon(MobileIcons.Copy, stringResource(R.string.mobile_copy_code), Modifier.size(dev.dshmobile.app.ui.theme.IconSize.Meta),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OptionalSelection(selectable) {
                Text(highlighted, Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall, color = palette.base, fontFamily = MonoFamily, softWrap = false)
            }
            if (!block.closed) Text(stringResource(R.string.mobile_code_incomplete), Modifier.padding(start = 14.dp, bottom = 12.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MarkdownTable(block: MarkdownBlock.Table, selectable: Boolean, onOpenLink: ((String) -> Unit)?, onLinkLongPress: () -> Unit) {
    val widths = remember(block) { block.header.indices.map { column ->
        val chars = (listOf(block.header) + block.rows).maxOf { it.getOrNull(column).orEmpty().length }
        (chars.coerceIn(10, 32) * 8 + 24).dp
    } }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.small,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        OptionalSelection(selectable) {
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                (listOf(block.header) + block.rows).forEachIndexed { rowIndex, row ->
                    Row(Modifier.background(if (rowIndex == 0) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer)) {
                        row.forEachIndexed { column, cell ->
                            InlineText(cell, onOpenLink, onLinkLongPress, Modifier.width(widths[column]).padding(12.dp), style = MaterialTheme.typography.bodyMedium, fontFamily = MonoFamily,
                                fontWeight = if (rowIndex == 0) FontWeight.Medium else FontWeight.Normal)
                        }
                    }
                    if (rowIndex < block.rows.size) HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun OptionalSelection(enabled: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (enabled) SelectionContainer(modifier, content = content) else Box(modifier) { content() }
}
