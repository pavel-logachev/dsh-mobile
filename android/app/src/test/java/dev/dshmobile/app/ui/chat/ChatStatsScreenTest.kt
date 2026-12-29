package dev.dshmobile.app.ui.chat

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.dshmobile.app.model.*
import dev.dshmobile.app.ui.StaticRepository
import dev.dshmobile.app.ui.chatState
import dev.dshmobile.app.ui.renderActivity
import dev.dshmobile.app.ui.MobileTheme
import dev.dshmobile.app.ui.withViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

private val officialStats = SessionStatistics(
    sessionStats = SessionStatsProjection(3, 301, 1_433_000.0, 3_259_000.0, 1_800.0, 1, 100_000.0, 29_800),
    tokenUsage = TokenUsageProjection(1_330_764, 160_899_840, 0, 269_587),
    contextPressure = ContextPressureProjection(pressureTokens = 95_000, projectedTokens = 115_000, contextWindow = 166_000),
)
private val pricedStats = officialStats.copy(sessionCost = SessionCostProjection(
    usd = 0.844, peakUsd = 0.0, offPeakUsd = 0.844, unpricedTokens = 0,
    uncachedInputUsd = 0.200, cacheReadUsd = 0.483, cacheWriteUsd = 0.0, outputUsd = 0.162, model = "deepseek-flash",
    rates = CostRates(cacheHit = CostRate(peak = 0.044, offPeak = 0.022), cacheMiss = CostRate(peak = 0.30, offPeak = 0.15), output = CostRate(peak = 1.20, offPeak = 0.60)),
))
private val statsCapabilities = MobileCapabilities(true, true, false, false, false, false, false, false, models = true, statistics = true)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w400dp-h1400dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ChatStatsScreenTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun show(stats: SessionStatistics?, isPeak: Boolean?, onClose: () -> Unit) = compose.setContent {
        MobileTheme { androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) { ChatStatsScreen(stats, isPeak, onClose) } }
    }

    @Test fun `priced statistics show exact rates, readings and the approximate peak note`() {
        var closed = false
        show(pricedStats, isPeak = true) { closed = true }
        compose.runOnIdle { renderActivity(compose.activity, "stats-priced-en") }
        listOf("115,000 of 166,000 tokens", "69%", "162,500,191", "99%", "23m 53s", "298 tok/s", "deepseek-flash", "$0.022", "$0.044", "$0.30").forEach {
            compose.onNodeWithText(it).assertExists("$it is missing")
        }
        compose.onNodeWithText("not a DeepSeek bill", substring = true).assertExists()
        compose.onNodeWithTag("chat_stats_peak").assert(hasAnyDescendant(hasText("Peak", substring = true)) or hasText("Peak", substring = true))
        compose.onNodeWithText("Approximate, by the UTC schedule", substring = true).assertExists()
        compose.onNodeWithText("Chinese public holidays are not included", substring = true).assertExists()
        compose.onNodeWithTag("chat_stats_close").performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test fun `official DSH without a pricing plugin has no cost section`() {
        show(officialStats, isPeak = false) {}
        compose.runOnIdle { renderActivity(compose.activity, "stats-official-en") }
        compose.onNodeWithText("Cost").assertDoesNotExist()
        compose.onNodeWithText("$", substring = true).assertDoesNotExist()
        compose.onNodeWithText("162,500,191").assertExists()
        compose.onNodeWithText("Off-peak, approximate").assertExists()
    }

    @Test fun `another provider has no DeepSeek tariff`() {
        show(officialStats, isPeak = null) {}
        compose.onNodeWithTag("chat_stats_peak").assertDoesNotExist()
        compose.onNodeWithText("DeepSeek", substring = true).assertDoesNotExist()
    }

    @Test fun `statistics screen without data remains usable and says so`() {
        show(null, isPeak = false) {}
        compose.onNodeWithText("No statistics for this chat yet.").assertExists()
        compose.onNodeWithTag("chat_stats_close").assertIsEnabled()
    }

    @Test @Config(qualifiers = "ru-rRU-w360dp-h1500dp-night") fun `Russian screen uses Russian numbers and says the peak is approximate`() {
        show(pricedStats, isPeak = true) {}
        compose.runOnIdle { renderActivity(compose.activity, "stats-priced-ru-dark") }
        listOf("$0,022", "$0,844", "23 мин 53 с", "298 токенов/с").forEach { compose.onAllNodesWithText(it).onFirst().assertExists("$it is missing") }
        compose.onNodeWithText("Ориентировочно, по расписанию UTC", substring = true).assertExists()
        compose.onNodeWithText("Китайские госпраздники не учтены", substring = true).assertExists()
    }

    @Test @Config(qualifiers = "ru-rRU-w320dp-h2600dp", fontScale = 2f) fun `large text on a narrow phone never splits a label`() {
        show(pricedStats, isPeak = true) {}
        compose.runOnIdle { renderActivity(compose.activity, "stats-priced-ru-2x") }
        listOf("Модель", "Сейчас", "Ходы").forEach { word ->
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            compose.onNodeWithText(word, useUnmergedTree = true).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(layouts)
            org.junit.Assert.assertEquals("$word must not be split", 1, layouts.single().lineCount)
        }
        compose.onNodeWithText("Ввод из кэша, вне пика", useUnmergedTree = true).assertExists()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w400dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ChatStatsEntryTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun `chat header shows the tariff and the menu shows model effort and opens statistics`() {
        val repo = StaticRepository(chatState("Synthetic answer", statsCapabilities, SessionModel("deepseek-official", "flash", "low"), pricedStats))
        withViewModel(repo) { vm ->
            compose.setContent { MobileTheme { ChatScreen(repo.state.collectAsState().value, vm, "chat", {}, {}) } }
            compose.onNode(hasContentDescription("approximate by the UTC schedule", substring = true) and hasAnyAncestor(hasTestTag("chat_tariff")), useUnmergedTree = true).assertExists()
            compose.runOnIdle { renderActivity(compose.activity, "chat-header-tariff") }
            compose.onNodeWithTag("chat_more").performClick()
            compose.onNodeWithText("flash (low)", useUnmergedTree = true).assertExists()
            compose.onNodeWithText("$0.844 · 298 tok/s", useUnmergedTree = true).assertExists()
            compose.onNode(hasText("eak, approximate", substring = true), useUnmergedTree = true).assertExists()
            compose.onNodeWithTag("chat_stats").performClick()
            compose.onNodeWithTag("chat_stats_screen").assertExists()
            compose.onNodeWithTag("chat_stats_close").performClick()
            compose.onNodeWithTag("chat_stats_screen").assertDoesNotExist()
        }
    }

    @Test fun `another provider keeps statistics without a DeepSeek tariff`() {
        val repo = StaticRepository(chatState("Synthetic answer", statsCapabilities, SessionModel("anthropic", "claude-sonnet"), officialStats))
        withViewModel(repo) { vm ->
            compose.setContent { MobileTheme { ChatScreen(repo.state.collectAsState().value, vm, "chat", {}, {}) } }
            compose.onNodeWithTag("chat_tariff", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithTag("chat_more").performClick()
            compose.onNodeWithTag("chat_stats").assertExists()
            compose.onNodeWithText("approximate", substring = true, useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test fun `a host without statistics shows neither the menu item nor the tariff`() {
        val repo = StaticRepository(chatState("Synthetic answer", statsCapabilities.copy(statistics = false), SessionModel("deepseek-official", "flash")))
        withViewModel(repo) { vm ->
            compose.setContent { MobileTheme { ChatScreen(repo.state.collectAsState().value, vm, "chat", {}, {}) } }
            compose.onNodeWithTag("chat_tariff", useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithTag("chat_more").performClick()
            compose.onNodeWithTag("chat_stats").assertDoesNotExist()
        }
    }
}
