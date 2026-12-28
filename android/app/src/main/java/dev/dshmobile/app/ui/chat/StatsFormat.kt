package dev.dshmobile.app.ui.chat

import dev.dshmobile.app.model.ContextPressureProjection
import dev.dshmobile.app.model.ModelSelection
import dev.dshmobile.app.model.SessionCostProjection
import dev.dshmobile.app.model.SessionStatistics
import dev.dshmobile.app.model.SessionStatsProjection
import dev.dshmobile.app.model.TokenUsageProjection
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Localized unit templates. The defaults are the English ones, so number rules are testable without resources. */
internal data class StatsText(
    val locale: Locale = Locale.US,
    val speed: String = "%1\$s tok/s",
    val cache: String = "cache %1\$s%%",
    val seconds: String = "%1\$ss",
    val minutes: String = "%1\$dm %2\$02ds",
    val hours: String = "%1\$dh %2\$02dm",
)

/** Session totals. A real but tiny amount is never shown as zero. */
internal fun formatUsd(value: Double, locale: Locale = Locale.US): String =
    if (value > 0 && value < 0.0005) "<$" + String.format(locale, "%.3f", 0.001) else "$" + String.format(locale, "%.3f", value)

/**
 * Published per-million rates are as fine as $0.0028, so they keep up to six decimals: $0.022 must not read as
 * $0.02. Trailing zeros go, but two decimals stay because these are prices ($0.30, not $0.3).
 */
internal fun formatRateUsd(value: Double, locale: Locale = Locale.US): String {
    val exact = BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
    val text = (if (exact.scale() < 2) exact.setScale(2) else exact).toPlainString()
    return "$" + text.replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
}

internal fun formatExactTokens(value: Long, locale: Locale = Locale.US): String = NumberFormat.getIntegerInstance(locale).format(value)

internal fun formatTps(value: Double, locale: Locale = Locale.US): String {
    val clamped = value.coerceAtLeast(0.0)
    val tenths = (clamped * 10).roundToLong()
    return if (tenths >= 100) clamped.roundToInt().toString() else String.format(locale, "%.1f", tenths / 10.0)
}

/** Matches the DSH compact duration vocabulary: 1.8s under a minute, 23m 53s below an hour, then 1h 05m. */
internal fun formatDuration(ms: Double, text: StatsText = StatsText()): String {
    val seconds = ms.coerceAtLeast(0.0) / 1_000.0
    val tenths = (seconds * 10).roundToLong()
    // Decide by the rounded value: 59.96 s is one minute, not "60s".
    if (tenths < 600) {
        val number = if (tenths % 10 == 0L) (tenths / 10).toString() else String.format(text.locale, "%.1f", tenths / 10.0)
        return String.format(text.locale, text.seconds, number)
    }
    val whole = seconds.roundToLong()
    return if (whole < 3_600) String.format(text.locale, text.minutes, whole / 60, whole % 60)
    else String.format(text.locale, text.hours, whole / 3_600, whole % 3_600 / 60)
}

internal fun cacheHitPercent(usage: TokenUsageProjection, locale: Locale = Locale.US): String? {
    val billed = usage.billedInputTokens
    if (billed <= 0L) return null
    if (usage.cacheReadTokens >= billed) return "100"
    val percent = usage.cacheReadTokens * 100.0 / billed
    val rounded = percent.roundToInt()
    // Only a complete hit is 100%.
    return if (rounded < 100) rounded.toString() else String.format(locale, "%.1f", percent.coerceAtMost(99.9))
}

internal fun sessionSpeed(stats: SessionStatistics?): Double? {
    val s = stats?.sessionStats ?: return null
    return if (s.decodeMs > 0 && s.decodeTokens > 0) s.decodeTokens * 1_000.0 / s.decodeMs else null
}

/** A new chat reports zeros; a page of zeros is an empty page. */
internal fun statisticsHasData(stats: SessionStatistics?): Boolean =
    stats != null && (stats.sessionStats.hasData() || stats.tokenUsage.hasData() || stats.sessionCost.hasData() || stats.contextPressure.hasData())
internal fun SessionStatsProjection?.hasData() = this != null && (turns > 0 || steps > 0)
internal fun TokenUsageProjection?.hasData() = this != null && totalTokens > 0
internal fun SessionCostProjection?.hasData() = this != null && (usd > 0 || unpricedTokens > 0)
internal fun ContextPressureProjection?.hasData() = this != null && (contextWindow ?: 0) > 0 && (projectedTokens ?: pressureTokens ?: 0) > 0

internal fun statsMenuSummary(stats: SessionStatistics?, text: StatsText = StatsText()): String? {
    val parts = mutableListOf<String>()
    stats?.sessionCost?.takeIf { it.usd > 0 }?.let { parts += formatUsd(it.usd, text.locale) }
    sessionSpeed(stats)?.let { parts += String.format(text.locale, text.speed, formatTps(it, text.locale)) }
    if (parts.isEmpty()) stats?.tokenUsage?.let { cacheHitPercent(it, text.locale) }?.let { parts += String.format(text.locale, text.cache, it) }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

/** Peak hours are a DeepSeek price rule; for any other provider the indicator would be wrong, so it is not shown. */
internal fun usesDeepSeekTariff(selection: ModelSelection?): Boolean =
    selection?.provider?.startsWith("deepseek", ignoreCase = true) == true
