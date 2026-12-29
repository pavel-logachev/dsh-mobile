package dev.dshmobile.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.dshmobile.app.model.ConnectionState
import dev.dshmobile.app.model.MobileState
import dev.dshmobile.app.ui.StaticRepository
import dev.dshmobile.app.ui.renderActivity
import dev.dshmobile.app.ui.MobileTheme
import dev.dshmobile.app.ui.withViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "ru-rRU-w400dp-h1600dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
class RateOnRuStoreTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private class Links(base: Context, val start: (Intent) -> Unit) : ContextWrapper(base) {
        override fun startActivity(intent: Intent) = start(intent)
    }
    private fun settings(start: (Intent) -> Unit, test: () -> Unit) {
        val repo = StaticRepository(MobileState(paired = true, hostName = "Synthetic PC", connection = ConnectionState.ONLINE))
        withViewModel(repo) { vm ->
            compose.setContent { CompositionLocalProvider(LocalContext provides Links(compose.activity, start)) {
                MobileTheme { SettingsScreen(repo.state.collectAsState().value, vm, onBack = {}) }
            } }
            test()
        }
    }

    @Test fun `the row opens the store page and nothing else`() {
        val intents = mutableListOf<Intent>()
        settings({ intents += it }) {
            compose.onNodeWithText("Оценить в RuStore").performScrollTo()
            compose.runOnIdle { renderActivity(compose.activity, "settings-rustore-ru") }
            compose.onNodeWithTag("rate_rustore").performClick()
            compose.runOnIdle {
                assertEquals(Intent.ACTION_VIEW, intents.single().action)
                assertEquals("https://www.rustore.ru/catalog/app/dev.dshmobile.app", intents.single().dataString)
                assertEquals("No tracking extras", null, intents.single().extras)
            }
            compose.onNodeWithTag("rate_rustore_failed").assertDoesNotExist()
        }
    }

    @Test @Config(qualifiers = "en-rUS-w400dp-h1600dp") fun `a phone that cannot open links gets the address as text`() = settings({ throw ActivityNotFoundException() }) {
        compose.onNodeWithText("Rate on RuStore").performScrollTo().performClick()
        compose.onNodeWithTag("rate_rustore_failed").assertTextContains("rustore.ru/catalog/app/dev.dshmobile.app", substring = true)
    }
}
