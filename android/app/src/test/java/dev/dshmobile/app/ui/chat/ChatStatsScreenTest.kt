package dev.dshmobile.app.ui.chat

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.dshmobile.app.data.CreateAcceptance
import dev.dshmobile.app.data.Invitation
import dev.dshmobile.app.data.MobileRepository
import dev.dshmobile.app.model.*
import dev.dshmobile.app.ui.MobileViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val sampleStats = SessionStatistics(
    sessionStats = SessionStatsProjection(3, 301, 1_433_000.0, 3_259_000.0, 1_800.0, 1, 100_000.0, 29_800),
    tokenUsage = TokenUsageProjection(1_330_764, 160_899_840, 0, 269_587),
    contextPressure = ContextPressureProjection(pressureTokens = 95_000, projectedTokens = 115_000, contextWindow = 166_000),
    sessionCost = SessionCostProjection(
        usd = 0.844, peakUsd = 0.0, offPeakUsd = 0.844, unpricedTokens = 0,
        uncachedInputUsd = 0.200, cacheReadUsd = 0.483, cacheWriteUsd = 0.0, outputUsd = 0.162,
        model = "deepseek-flash",
        rates = CostRates(
            cacheHit = CostRate(peak = 0.006, offPeak = 0.003),
            cacheMiss = CostRate(peak = 0.30, offPeak = 0.15),
            output = CostRate(peak = 1.20, offPeak = 0.60),
        ),
    ),
)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w400dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatStatsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun capture(name: String) {
        System.getenv("DSH_ANDROID_RENDER_DIR")?.let { output -> compose.runOnIdle {
            val view = compose.activity.window.decorView
            val image = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            java.io.File(output, "$name.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        } }
    }

    @Test fun `statistics screen shows the local DSH readings, tariff icons and closes`() {
        var closed = false
        compose.setContent { MaterialTheme { ChatStatsScreen(sampleStats, isPeak = true) { closed = true } } }
        capture("chat-stats-screen-peak")
        compose.onNodeWithTag("chat_stats_screen").assertExists()
        compose.onNodeWithTag("chat_stats_scroll").assertExists()
        compose.onNodeWithTag("chat_stats_peak").assertExists()
        assertTrue(compose.onAllNodesWithText("peak").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithContentDescription("Peak now").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("162,500,191 tok").assertExists()
        compose.onNodeWithText("$0.003 / $0.15 / $0.60").assertExists()
        compose.onNodeWithText("$0.006 / $0.30 / $1.20").assertExists()
        assertTrue(compose.onAllNodesWithText("deepseek-flash", substring = true).fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithTag("chat_stats_close").performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test fun `statistics screen without data remains usable and says so`() {
        compose.setContent { MaterialTheme { ChatStatsScreen(null, isPeak = false) {} } }
        compose.onNodeWithTag("chat_stats_screen").assertExists()
        compose.onNodeWithText("No statistics available for this chat.").assertExists()
        assertTrue(compose.onAllNodesWithContentDescription("Off-peak now").fetchSemanticsNodes().isNotEmpty())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w400dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
class ChatStatsEntryTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private class Repo : MobileRepository {
        override val state = MutableStateFlow(MobileState(
            paired = true, connection = ConnectionState.ONLINE,
            capabilities = MobileCapabilities(true, true, false, false, false, false, false, false, models = true, statistics = true),
            workspaces = listOf(Workspace("w", "dsh-mobile", true)),
            snapshot = SessionSnapshot(
                SessionSummary("chat", "Synthetic audit", "w", 1, false, true),
                listOf(ChatMessage("message", "assistant", "Synthetic answer", 1)), 1, false, "idle",
                model = SessionModel("deepseek", "flash", "low"), statistics = sampleStats,
            ),
        ))
        override val acceptedCreate = MutableStateFlow<CreateAcceptance?>(null)
        override suspend fun restore() {}
        override suspend fun refresh() {}
        override suspend fun pair(invitationJson: String, deviceName: String) {}
        override suspend fun pair(invitation: Invitation, deviceName: String) {}
        override suspend fun selectSession(sessionId: String) {}
        override suspend fun createSession(workspaceId: String, presetId: String?, requestId: String) {}
        override suspend fun updateDraft(text: String) {}
        override suspend fun sendMessage(text: String) {}
        override suspend fun cancelRun() {}
        override suspend fun resolvePending() {}
        override suspend fun abandonPending() {}
        override suspend fun forget() {}
        override suspend fun setForeground(active: Boolean) {}
        override fun close() {}
    }

    private fun capture(name: String) {
        System.getenv("DSH_ANDROID_RENDER_DIR")?.let { output -> compose.runOnIdle {
            val view = compose.activity.window.decorView
            val image = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            java.io.File(output, "$name.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        } }
    }

    @Test fun `chat header shows the tariff dollar icon and overflow menu shows model effort and opens statistics`() {
        val repo = Repo()
        val vm = MobileViewModel(RuntimeEnvironment.getApplication()) { repo }
        try {
            val initial = repo.state.value
            compose.setContent { MaterialTheme { ChatScreen(initial, vm, "chat", {}, {}) } }
            compose.onNodeWithTag("chat_tariff_icon", useUnmergedTree = true).assertExists()
            assertTrue(
                compose.onAllNodesWithContentDescription("Peak now", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() ||
                    compose.onAllNodesWithContentDescription("Off-peak now", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            )
            capture("chat-header-dot")
            compose.onNodeWithTag("chat_more").performClick()
            compose.onNodeWithTag("chat_stats").assertExists()
            assertTrue(compose.onAllNodesWithText("flash (low)", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            assertTrue(
                compose.onAllNodesWithText("off-peak", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() ||
                    compose.onAllNodesWithText("peak", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            )
            capture("chat-menu-stats")
            compose.onNodeWithTag("chat_stats").performClick()
            compose.onNodeWithTag("chat_stats_screen").assertExists()
            capture("chat-stats-from-menu")
            compose.onNodeWithTag("chat_stats_close").performClick()
            compose.onNodeWithTag("chat_stats_screen").assertDoesNotExist()
        } finally {
            androidx.lifecycle.ViewModelStore().apply { put("vm", vm); clear() }
        }
    }
}
