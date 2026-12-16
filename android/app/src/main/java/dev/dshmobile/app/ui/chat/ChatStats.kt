package dev.dshmobile.app.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.dshmobile.app.R
import dev.dshmobile.app.model.ContextPressureProjection
import dev.dshmobile.app.model.CostRates
import dev.dshmobile.app.model.SessionCostProjection
import dev.dshmobile.app.model.SessionStatistics
import dev.dshmobile.app.model.SessionStatsProjection
import dev.dshmobile.app.model.TokenUsageProjection
import dev.dshmobile.app.model.isPeakAt
import dev.dshmobile.app.ui.MobileIcons
import dev.dshmobile.app.ui.theme.IconSize
import dev.dshmobile.app.ui.theme.LocalMobileColors
import dev.dshmobile.app.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Peak status is recomputed across the hour boundary without recomposing on every tick. */
@Composable
internal fun rememberIsPeakNow(): Boolean {
    val state = produceState(initialValue = isPeakAt(System.currentTimeMillis())) {
        while (true) {
            delay(15_000)
            val next = isPeakAt(System.currentTimeMillis())
            if (next != value) value = next
        }
    }
    return state.value
}

@Composable
internal fun PeakDot(isPeak: Boolean, modifier: Modifier = Modifier, current: Boolean = true) {
    val description = if (current) stringResource(if (isPeak) R.string.mobile_stats_peak_now else R.string.mobile_stats_offpeak_now)
    else stringResource(if (isPeak) R.string.mobile_stats_peak else R.string.mobile_stats_offpeak)
    Box(modifier.size(8.dp).clip(CircleShape)
        .background(if (isPeak) LocalMobileColors.current.warningIndicator else LocalMobileColors.current.success)
        .semantics { contentDescription = description })
}

@Composable
internal fun PeakStatusLabel(isPeak: Boolean, modifier: Modifier = Modifier, dotModifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PeakDot(isPeak, dotModifier)
        Text(stringResource(if (isPeak) R.string.mobile_stats_peak else R.string.mobile_stats_offpeak),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ChatStatsOverlay(stats: SessionStatistics?, isPeak: Boolean, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { ChatStatsScreen(stats, isPeak, onClose) }
    }
}

@Composable
internal fun ChatStatsScreen(stats: SessionStatistics?, isPeak: Boolean, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag("chat_stats_screen")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("chat_stats_close")) {
                Icon(MobileIcons.ChevronLeft, stringResource(R.string.mobile_back))
            }
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(stringResource(R.string.mobile_stats_title), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(stats?.sessionCost?.model?.takeIf { it.isNotBlank() } ?: stringResource(R.string.mobile_stats_this_session),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Box(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    PeakStatusLabel(isPeak, modifier = Modifier.testTag("chat_stats_peak"))
                }
            }
        }
        if (!statisticsHasData(stats)) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.mobile_stats_empty), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("chat_stats_scroll"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroRow(stats)
            ContextCard(stats?.contextPressure)
            SessionCard(stats?.sessionStats)
            TokensCard(stats?.tokenUsage, stats?.sessionCost)
            RatesCard(stats?.sessionCost?.rates)
            Text(stringResource(R.string.mobile_stats_schedule), Modifier.padding(top = 4.dp, bottom = 20.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeroRow(stats: SessionStatistics?) {
    val cost = stats?.sessionCost
    val usage = stats?.tokenUsage
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCard(stringResource(R.string.mobile_stats_api_cost), cost?.let { formatUsd(it.usd) } ?: "—", Modifier.weight(1.4f))
        StatCard(stringResource(R.string.mobile_stats_cache_hit), usage?.let { cacheHitPercent(it) }?.let { "$it%" } ?: "—", Modifier.weight(1f))
        StatCard(stringResource(R.string.mobile_stats_speed), sessionSpeed(stats)?.let { "${formatTps(it)} tok/s" } ?: "—", Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(label.uppercase(), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, Modifier.padding(top = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ContextCard(pressure: ContextPressureProjection?) {
    val window = pressure?.contextWindow?.takeIf { it > 0 } ?: return
    val used = pressure.projectedTokens ?: pressure.pressureTokens ?: return
    val percent = ((used.toDouble() / window) * 100).roundToInt().coerceIn(0, 100)
    SectionCard(stringResource(R.string.mobile_stats_context), "$percent%") {
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(5.dp).clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth(percent / 100f).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.onSurface))
        }
        Text("${formatCompactTokens(used)} / ${formatCompactTokens(window)}", Modifier.padding(top = 6.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SessionCard(stats: SessionStatsProjection?) {
    if (stats == null) return
    val speed = if (stats.decodeMs > 0 && stats.decodeTokens > 0) stats.decodeTokens * 1_000.0 / stats.decodeMs else null
    val count = stringResource(R.string.mobile_stats_turns_steps, stats.turns, stats.steps)
    SectionCard(stringResource(R.string.mobile_stats_session), count) {
        if (stats.llmMs > 0) StatRow(stringResource(R.string.mobile_stats_llm_time), formatDuration(stats.llmMs))
        if (stats.toolMs > 0) StatRow(stringResource(R.string.mobile_stats_tool_time), formatDuration(stats.toolMs))
        if (stats.ttftSteps > 0) StatRow(stringResource(R.string.mobile_stats_ttft), formatDuration(stats.ttftMs / stats.ttftSteps))
        if (speed != null) StatRow(stringResource(R.string.mobile_stats_tps), "${formatTps(speed)} tok/s")
    }
}

@Composable
private fun TokensCard(usage: TokenUsageProjection?, cost: SessionCostProjection?) {
    if (usage == null && cost == null) return
    val total = usage?.totalTokens
    SectionCard(stringResource(R.string.mobile_stats_tokens), total?.let { formatExactTokens(it) + " tok" }) {
        usage?.let { u ->
            cacheHitPercent(u)?.let { StatRow(stringResource(R.string.mobile_stats_cache_hit), "$it%") }
            StatRow(stringResource(R.string.mobile_stats_uncached), tokenValue(u.uncachedInputTokens, cost?.uncachedInputUsd))
            StatRow(stringResource(R.string.mobile_stats_cached), tokenValue(u.cacheReadTokens, cost?.cacheReadUsd))
            if (u.cacheWriteTokens > 0) StatRow(stringResource(R.string.mobile_stats_cache_write), tokenValue(u.cacheWriteTokens, cost?.cacheWriteUsd))
            StatRow(stringResource(R.string.mobile_stats_output), tokenValue(u.outputTokens, cost?.outputUsd))
        }
        if (cost != null) {
            if (cost.usd > 0) {
                StatRow(stringResource(R.string.mobile_stats_api_cost), formatUsd(cost.usd))
                if (cost.peakUsd > 0) StatRow(stringResource(R.string.mobile_stats_peak_tariff), formatUsd(cost.peakUsd))
                if (cost.offPeakUsd > 0) StatRow(stringResource(R.string.mobile_stats_offpeak_tariff), formatUsd(cost.offPeakUsd))
            }
            if (cost.unpricedTokens > 0) StatRow(stringResource(R.string.mobile_stats_unpriced), formatExactTokens(cost.unpricedTokens) + " tok")
            cost.model?.takeIf { it.isNotBlank() }?.let { StatRow(stringResource(R.string.mobile_stats_provider_model), it) }
        }
    }
}

@Composable
private fun tokenValue(tokens: Long, usd: Double?): String {
    val base = formatExactTokens(tokens) + " tok"
    return if (usd != null && usd > 0) "$base · ${formatUsd(usd)}" else base
}

@Composable
private fun RatesCard(rates: CostRates?) {
    if (rates == null) return
    SectionCard(stringResource(R.string.mobile_stats_rates), stringResource(R.string.mobile_stats_rates_columns)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PeakDot(false, current = false)
                Text(stringResource(R.string.mobile_stats_offpeak), style = MaterialTheme.typography.bodySmall)
            }
            Text("${formatRateUsd(rates.cacheHit.offPeak)} / ${formatRateUsd(rates.cacheMiss.offPeak)} / ${formatRateUsd(rates.output.offPeak)}",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, fontWeight = FontWeight.Medium)
        }
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PeakDot(true, current = false)
                Text(stringResource(R.string.mobile_stats_peak), style = MaterialTheme.typography.bodySmall)
            }
            Text("${formatRateUsd(rates.cacheHit.peak)} / ${formatRateUsd(rates.cacheMiss.peak)} / ${formatRateUsd(rates.output.peak)}",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SectionCard(title: String, headerValue: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                Text(title.uppercase(), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                headerValue?.let { Text(it, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End) }
            }
            content()
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End, fontWeight = FontWeight.Medium)
    }
}
