package dev.dshmobile.app.ui.chat

import dev.dshmobile.app.model.SessionStatistics
import dev.dshmobile.app.model.TokenUsageProjection
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal fun formatUsd(value: Double): String = String.format(Locale.US, "$%.3f", value)

internal fun formatRateUsd(value: Double): String {
    val text = if (value >= 0.01) String.format(Locale.US, "%.2f", value)
    else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    return "$" + text
}

internal fun formatExactTokens(value: Long): String = NumberFormat.getIntegerInstance(Locale.US).format(value)

internal fun formatCompactTokens(value: Long): String {
    if (value < 1_000) return value.toString()
    val (scaled, suffix) = if (value < 1_000_000) value / 1_000.0 to "K" else value / 1_000_000.0 to "M"
    val rounded = if (scaled >= 100) scaled.roundToInt().toString() else {
        val oneDecimal = (scaled * 10).roundToLong() / 10.0
        if (oneDecimal == oneDecimal.toLong().toDouble()) oneDecimal.toLong().toString() else oneDecimal.toString()
    }
    return rounded + suffix
}

internal fun formatTps(value: Double): String {
    val clamped = value.coerceAtLeast(0.0)
    return if (clamped >= 10) clamped.roundToInt().toString() else ((clamped * 10).roundToLong() / 10.0).toString()
}

/** Matches the DSH compact duration vocabulary: 23m 53s below an hour, 1.8s under a minute. */
internal fun formatDuration(ms: Double): String {
    val seconds = ms.coerceAtLeast(0.0) / 1_000.0
    if (seconds < 60) {
        val tenths = (seconds * 10).roundToLong()
        return if (tenths % 10 == 0L) "${tenths / 10}s" else String.format(Locale.US, "%.1fs", tenths / 10.0)
    }
    val whole = seconds.roundToLong()
    return "${whole / 60}m ${(whole % 60).toString().padStart(2, '0')}s"
}

internal fun cacheHitPercent(usage: TokenUsageProjection): String? {
    val billed = usage.billedInputTokens
    if (billed <= 0L) return null
    if (usage.cacheReadTokens >= billed) return "100"
    val percent = usage.cacheReadTokens * 100.0 / billed
    val rounded = percent.roundToInt()
    return if (rounded < 100) rounded.toString() else String.format(Locale.US, "%.1f", percent)
}

internal fun sessionSpeed(stats: SessionStatistics?): Double? {
    val s = stats?.sessionStats ?: return null
    return if (s.decodeMs > 0 && s.decodeTokens > 0) s.decodeTokens * 1_000.0 / s.decodeMs else null
}

internal fun statisticsHasData(stats: SessionStatistics?): Boolean =
    stats != null && (stats.sessionStats != null || stats.tokenUsage != null || stats.sessionCost != null || stats.contextPressure != null)

internal fun statsMenuSummary(stats: SessionStatistics?): String? {
    val parts = mutableListOf<String>()
    stats?.sessionCost?.takeIf { it.usd > 0 }?.let { parts += formatUsd(it.usd) }
    sessionSpeed(stats)?.let { parts += "${formatTps(it)} tok/s" }
    if (parts.isEmpty()) stats?.tokenUsage?.let { cacheHitPercent(it) }?.let { parts += "cache $it%" }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
