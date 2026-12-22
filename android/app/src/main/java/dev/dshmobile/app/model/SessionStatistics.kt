package dev.dshmobile.app.model

import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@Serializable data class SessionStatsProjection(
    val turns: Int, val steps: Int, val llmMs: Double, val toolMs: Double,
    val ttftMs: Double, val ttftSteps: Int, val decodeMs: Double, val decodeTokens: Long,
)
@Serializable data class TokenUsageProjection(
    val uncachedInputTokens: Long, val cacheReadTokens: Long, val cacheWriteTokens: Long, val outputTokens: Long,
) {
    val billedInputTokens: Long get() = uncachedInputTokens + cacheReadTokens + cacheWriteTokens
    val totalTokens: Long get() = billedInputTokens + outputTokens
}
@Serializable data class ContextPressureProjection(val pressureTokens: Long? = null, val projectedTokens: Long? = null, val contextWindow: Long? = null)
@Serializable data class CostRate(val peak: Double, val offPeak: Double)
@Serializable data class CostRates(val cacheHit: CostRate, val cacheMiss: CostRate, val output: CostRate)
@Serializable data class SessionCostProjection(
    val usd: Double, val peakUsd: Double, val offPeakUsd: Double, val unpricedTokens: Long,
    val uncachedInputUsd: Double? = null, val cacheReadUsd: Double? = null, val cacheWriteUsd: Double? = null, val outputUsd: Double? = null,
    val model: String? = null, val rates: CostRates? = null,
)
@Serializable data class SessionStatistics(
    val sessionStats: SessionStatsProjection? = null,
    val tokenUsage: TokenUsageProjection? = null,
    val contextPressure: ContextPressureProjection? = null,
    val sessionCost: SessionCostProjection? = null,
)

/**
 * Published DeepSeek API peak windows: weekdays 01:00-04:00 and 06:00-10:00 UTC.
 * The optional local DSH pricing plugin does not model Chinese public holidays either.
 */
private val PEAK_WINDOWS = intArrayOf(1, 4, 6, 10)

fun isPeakAt(epochMillis: Long): Boolean {
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
    calendar.timeInMillis = epochMillis
    val day = calendar.get(Calendar.DAY_OF_WEEK)
    if (day == Calendar.SATURDAY || day == Calendar.SUNDAY) return false
    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    var index = 0
    while (index < PEAK_WINDOWS.size) {
        if (hour >= PEAK_WINDOWS[index] && hour < PEAK_WINDOWS[index + 1]) return true
        index += 2
    }
    return false
}

/** End of the current peak window in epoch milliseconds, or null outside peak hours. */
fun peakEndsAt(epochMillis: Long): Long? {
    if (!isPeakAt(epochMillis)) return null
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
    calendar.timeInMillis = epochMillis
    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    calendar.set(Calendar.MINUTE, 0)
    calendar.set(Calendar.SECOND, 0)
    calendar.set(Calendar.MILLISECOND, 0)
    calendar.set(Calendar.HOUR_OF_DAY, if (hour < 4) 4 else 10)
    return calendar.timeInMillis
}
