package dev.dshmobile.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.dshmobile.app.R
import dev.dshmobile.app.model.ContextPressureProjection
import dev.dshmobile.app.model.CostRate
import dev.dshmobile.app.model.CostRates
import dev.dshmobile.app.model.SessionCostProjection
import dev.dshmobile.app.model.SessionStatistics
import dev.dshmobile.app.model.SessionStatsProjection
import dev.dshmobile.app.model.TokenUsageProjection
import dev.dshmobile.app.model.isPeakAt
import dev.dshmobile.app.model.peakEndsAt
import dev.dshmobile.app.ui.MobileIcons
import dev.dshmobile.app.ui.components.shortTime
import dev.dshmobile.app.ui.theme.IconSize
import dev.dshmobile.app.ui.theme.LocalMobileColors
import dev.dshmobile.app.ui.theme.Spacing
import dev.dshmobile.app.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Approximate DeepSeek peak status. Re-read while the screen is visible; nothing ticks in the background. */
@Composable
internal fun rememberIsPeakNow(): Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = produceState(initialValue = isPeakAt(System.currentTimeMillis()), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = isPeakAt(System.currentTimeMillis())
                delay(15_000)
            }
        }
    }
    return state.value
}

/** Number and unit rules of the current app language. */
@Composable
internal fun statsText(): StatsText = StatsText(
    locale = LocalConfiguration.current.locales[0],
    speed = stringResource(R.string.mobile_stats_unit_speed),
    cache = stringResource(R.string.mobile_stats_unit_cache),
    seconds = stringResource(R.string.mobile_stats_unit_seconds),
    minutes = stringResource(R.string.mobile_stats_unit_minutes),
    hours = stringResource(R.string.mobile_stats_unit_hours),
)

@Composable
internal fun TariffIcon(isPeak: Boolean, modifier: Modifier = Modifier, described: Boolean = true) {
    val description = stringResource(if (isPeak) R.string.mobile_stats_peak_description else R.string.mobile_stats_offpeak_description)
    Icon(MobileIcons.Dollar, description.takeIf { described }, modifier.size(IconSize.Meta),
        tint = if (isPeak) LocalMobileColors.current.warningIndicator else LocalMobileColors.current.success)
}

/** Chat header: the dollar alone means off-peak; peak also gets a word, so color is not the only signal. */
@Composable
internal fun HeaderTariff(isPeak: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.XXS)) {
        TariffIcon(isPeak)
        if (isPeak) Text(stringResource(R.string.mobile_stats_peak_short), maxLines = 1, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Menu line: always says that the reading is approximate. */
@Composable
internal fun PeakStatusLabel(isPeak: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        TariffIcon(isPeak, described = false)
        Text(stringResource(if (isPeak) R.string.mobile_stats_peak_now else R.string.mobile_stats_offpeak_now),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** [isPeak] is null when the chat model is not billed by the DeepSeek schedule. */
@Composable
internal fun ChatStatsOverlay(stats: SessionStatistics?, isPeak: Boolean?, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { ChatStatsScreen(stats, isPeak, onClose) }
    }
}

/** Same page anatomy as Settings: flat sections under hairlines, one label and one reading per row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatStatsScreen(stats: SessionStatistics?, isPeak: Boolean?, onClose: () -> Unit) {
    val text = statsText()
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag("chat_stats_screen")) {
        CenterAlignedTopAppBar(title = { Text(stringResource(R.string.mobile_stats_title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onClose, modifier = Modifier.testTag("chat_stats_close")) { Icon(MobileIcons.ChevronLeft, stringResource(R.string.mobile_back)) } },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = Spacing.XL).testTag("chat_stats_scroll")) {
            if (!statisticsHasData(stats)) Text(stringResource(R.string.mobile_stats_empty), Modifier.padding(horizontal = Spacing.Gutter, vertical = Spacing.L),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            stats?.contextPressure?.takeIf { it.hasData() }?.let { ContextSection(it, text) }
            // Only a pricing plugin on the computer reports cost; without it there is no section and no dash.
            stats?.sessionCost?.takeIf { it.hasData() }?.let { CostSection(it, text) }
            stats?.tokenUsage?.takeIf { it.hasData() }?.let { TokensSection(it, text) }
            stats?.sessionStats?.takeIf { it.hasData() }?.let { WorkSection(it, sessionSpeed(stats), text) }
            if (isPeak != null) TariffSection(isPeak)
        }
    }
}

@Composable
private fun ContextSection(pressure: ContextPressureProjection, text: StatsText) {
    val window = pressure.contextWindow?.takeIf { it > 0 } ?: return
    val used = pressure.projectedTokens ?: pressure.pressureTokens ?: return
    val percent = ((used.toDouble() / window) * 100).roundToInt().coerceIn(0, 100)
    StatsSection(stringResource(R.string.mobile_stats_context)) {
        StatRow(stringResource(R.string.mobile_stats_context_used, formatExactTokens(used, text.locale), formatExactTokens(window, text.locale)),
            stringResource(R.string.mobile_stats_percent, percent.toString()))
        Box(Modifier.fillMaxWidth().padding(vertical = Spacing.XS).height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth(percent / 100f).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.onSurface))
        }
    }
}

@Composable
private fun CostSection(cost: SessionCostProjection, text: StatsText) {
    StatsSection(stringResource(R.string.mobile_stats_cost)) {
        StatRow(stringResource(R.string.mobile_stats_total), formatUsd(cost.usd, text.locale))
        @Composable fun part(label: Int, usd: Double?) { if (usd != null && usd > 0) StatRow(stringResource(label), formatUsd(usd, text.locale)) }
        part(R.string.mobile_stats_uncached, cost.uncachedInputUsd)
        part(R.string.mobile_stats_cached, cost.cacheReadUsd)
        part(R.string.mobile_stats_cache_write, cost.cacheWriteUsd)
        part(R.string.mobile_stats_output, cost.outputUsd)
        part(R.string.mobile_stats_peak, cost.peakUsd)
        part(R.string.mobile_stats_offpeak, cost.offPeakUsd)
        if (cost.unpricedTokens > 0) StatRow(stringResource(R.string.mobile_stats_unpriced), formatExactTokens(cost.unpricedTokens, text.locale))
        cost.model?.takeIf { it.isNotBlank() }?.let { StatRow(stringResource(R.string.mobile_stats_model), it) }
        cost.rates?.let { RatesTable(it, text) }
        Note(stringResource(R.string.mobile_stats_cost_source))
    }
}

@Composable
private fun RatesTable(rates: CostRates, text: StatsText) {
    // Three price columns do not fit large text; the same numbers then read as ordinary rows.
    if (LocalDensity.current.fontScale > 1.3f) {
        Text(stringResource(R.string.mobile_stats_rates), Modifier.padding(top = Spacing.M), style = MaterialTheme.typography.labelMedium)
        listOf(R.string.mobile_stats_uncached to rates.cacheMiss, R.string.mobile_stats_cached to rates.cacheHit, R.string.mobile_stats_output to rates.output).forEach { (label, rate) ->
            listOf(R.string.mobile_stats_offpeak to rate.offPeak, R.string.mobile_stats_peak to rate.peak).forEach { (tariff, usd) ->
                StatRow(stringResource(label) + ", " + stringResource(tariff).lowercase(text.locale), formatRateUsd(usd, text.locale))
            }
        }
        return
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(top = Spacing.M, bottom = Spacing.XS), verticalAlignment = Alignment.Bottom) {
        Text(stringResource(R.string.mobile_stats_rates), Modifier.weight(1.4f), style = MaterialTheme.typography.labelMedium)
        listOf(R.string.mobile_stats_offpeak, R.string.mobile_stats_peak).forEach { label ->
            Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = muted, textAlign = TextAlign.End)
        }
    }
    @Composable fun rate(label: Int, value: CostRate) = Row(Modifier.fillMaxWidth().padding(vertical = Spacing.XS).semantics(mergeDescendants = true) {}) {
        Text(stringResource(label), Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium, color = muted)
        listOf(value.offPeak, value.peak).forEach { usd ->
            Text(formatRateUsd(usd, text.locale), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.tabular(), textAlign = TextAlign.End)
        }
    }
    rate(R.string.mobile_stats_uncached, rates.cacheMiss)
    rate(R.string.mobile_stats_cached, rates.cacheHit)
    rate(R.string.mobile_stats_output, rates.output)
}

@Composable
private fun TokensSection(usage: TokenUsageProjection, text: StatsText) {
    StatsSection(stringResource(R.string.mobile_stats_tokens)) {
        StatRow(stringResource(R.string.mobile_stats_total), formatExactTokens(usage.totalTokens, text.locale))
        StatRow(stringResource(R.string.mobile_stats_uncached), formatExactTokens(usage.uncachedInputTokens, text.locale))
        StatRow(stringResource(R.string.mobile_stats_cached), formatExactTokens(usage.cacheReadTokens, text.locale))
        if (usage.cacheWriteTokens > 0) StatRow(stringResource(R.string.mobile_stats_cache_write), formatExactTokens(usage.cacheWriteTokens, text.locale))
        StatRow(stringResource(R.string.mobile_stats_output), formatExactTokens(usage.outputTokens, text.locale))
        cacheHitPercent(usage, text.locale)?.let { StatRow(stringResource(R.string.mobile_stats_cache_hit), stringResource(R.string.mobile_stats_percent, it)) }
    }
}

@Composable
private fun WorkSection(stats: SessionStatsProjection, speed: Double?, text: StatsText) {
    StatsSection(stringResource(R.string.mobile_stats_work)) {
        StatRow(stringResource(R.string.mobile_stats_turns), formatExactTokens(stats.turns.toLong(), text.locale))
        StatRow(stringResource(R.string.mobile_stats_steps), formatExactTokens(stats.steps.toLong(), text.locale))
        if (stats.llmMs > 0) StatRow(stringResource(R.string.mobile_stats_llm_time), formatDuration(stats.llmMs, text))
        if (stats.toolMs > 0) StatRow(stringResource(R.string.mobile_stats_tool_time), formatDuration(stats.toolMs, text))
        if (stats.ttftSteps > 0) StatRow(stringResource(R.string.mobile_stats_ttft), formatDuration(stats.ttftMs / stats.ttftSteps, text))
        if (speed != null) StatRow(stringResource(R.string.mobile_stats_speed), String.format(text.locale, text.speed, formatTps(speed, text.locale)))
    }
}

@Composable
private fun TariffSection(isPeak: Boolean) {
    val until = if (isPeak) remember { peakEndsAt(System.currentTimeMillis()) } else null
    StatsSection(stringResource(R.string.mobile_stats_tariff)) {
        StatRow(stringResource(R.string.mobile_stats_now), when {
            until != null -> stringResource(R.string.mobile_stats_peak_until, shortTime(until))
            isPeak -> stringResource(R.string.mobile_stats_peak_now)
            else -> stringResource(R.string.mobile_stats_offpeak_now)
        }, Modifier.testTag("chat_stats_peak")) { TariffIcon(isPeak, described = false) }
        Note(stringResource(R.string.mobile_stats_schedule))
    }
}

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(top = Spacing.XS), style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun StatsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    HorizontalDivider(Modifier.padding(top = Spacing.L), color = MaterialTheme.colorScheme.outlineVariant)
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.Gutter).padding(top = Spacing.L)) {
        Text(title, Modifier.padding(bottom = Spacing.XS).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

/** Label left, reading right. When large text does not fit both, the reading moves under its label instead of splitting words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatRow(label: String, value: String, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null) {
    FlowRow(modifier.fillMaxWidth().padding(vertical = Spacing.XS).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.padding(end = Spacing.M), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            leading?.invoke()
            Text(value, style = MaterialTheme.typography.bodyMedium.tabular())
        }
    }
}
