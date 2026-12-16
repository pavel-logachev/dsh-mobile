package dev.dshmobile.app.ui.chat

import dev.dshmobile.app.model.SessionCostProjection
import dev.dshmobile.app.model.SessionStatistics
import dev.dshmobile.app.model.SessionStatsProjection
import dev.dshmobile.app.model.TokenUsageProjection
import dev.dshmobile.app.model.isPeakAt
import dev.dshmobile.app.model.peakEndsAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class StatsFormatTest {
    private fun utc(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test fun `peak windows follow the published UTC weekday schedule`() {
        assertFalse(isPeakAt(utc(14, 0, 59)))
        assertTrue(isPeakAt(utc(14, 1)))
        assertTrue(isPeakAt(utc(14, 3, 59)))
        assertFalse(isPeakAt(utc(14, 4)))
        assertFalse(isPeakAt(utc(14, 5, 59)))
        assertTrue(isPeakAt(utc(14, 6)))
        assertTrue(isPeakAt(utc(14, 9, 59)))
        assertFalse(isPeakAt(utc(14, 10)))
        assertFalse("Saturday is off-peak", isPeakAt(utc(19, 2)))
        assertFalse("Sunday is off-peak", isPeakAt(utc(20, 8)))
        assertEquals(utc(14, 4), peakEndsAt(utc(14, 1)))
        assertEquals(utc(14, 10), peakEndsAt(utc(14, 6)))
        assertNull(peakEndsAt(utc(14, 12)))
    }

    @Test fun `stats readings format like the DSH client`() {
        assertEquals("$0.844", formatUsd(0.844))
        assertEquals("$0.003", formatRateUsd(0.003))
        assertEquals("$0.006", formatRateUsd(0.006))
        assertEquals("$0.15", formatRateUsd(0.15))
        assertEquals("$0.30", formatRateUsd(0.3))
        assertEquals("$0.60", formatRateUsd(0.6))
        assertEquals("$1.20", formatRateUsd(1.2))
        assertEquals("162,500,191", formatExactTokens(162_500_191))
        assertEquals("163M", formatCompactTokens(162_500_191))
        assertEquals("298", formatTps(298.4))
        assertEquals("8.2", formatTps(8.24))
        assertEquals("1.8s", formatDuration(1_800.0))
        assertEquals("45.2s", formatDuration(45_200.0))
        assertEquals("23m 53s", formatDuration(1_433_000.0))
        assertEquals("54m 19s", formatDuration(3_259_000.0))
    }

    @Test fun `cache hit and menu summary use the session projections`() {
        val usage = TokenUsageProjection(
            uncachedInputTokens = 1_330_764, cacheReadTokens = 160_899_840, cacheWriteTokens = 0, outputTokens = 269_587,
        )
        assertEquals("99", cacheHitPercent(usage))
        assertEquals("100", cacheHitPercent(TokenUsageProjection(0, 1_000, 0, 10)))
        assertNull(cacheHitPercent(TokenUsageProjection(0, 0, 0, 10)))
        val stats = SessionStatistics(
            sessionStats = SessionStatsProjection(3, 301, 1_433_000.0, 3_259_000.0, 1_800.0, 1, 100_000.0, 29_800),
            tokenUsage = usage,
            sessionCost = SessionCostProjection(usd = 0.844, peakUsd = 0.0, offPeakUsd = 0.844, unpricedTokens = 0),
        )
        assertEquals("$0.844 · 298 tok/s", statsMenuSummary(stats))
        assertTrue(statisticsHasData(stats))
        assertFalse(statisticsHasData(null))
    }
}
