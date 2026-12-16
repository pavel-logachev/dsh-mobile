package dev.dshmobile.app.ui.newchat

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.dshmobile.app.model.CatalogModel
import dev.dshmobile.app.model.ConnectionState
import dev.dshmobile.app.model.MobileCapabilities
import dev.dshmobile.app.model.MobileState
import dev.dshmobile.app.model.ModelCatalog
import dev.dshmobile.app.model.ModelSelection
import dev.dshmobile.app.model.Preset
import dev.dshmobile.app.model.ReasoningEffort
import dev.dshmobile.app.model.Workspace
import dev.dshmobile.app.ui.chat.ModelSheet
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class NewChatModelPickerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private data class Created(val workspace: String, val preset: String?, val selection: ModelSelection?, val team: Boolean?)
    private val catalog = ModelCatalog(listOf(
        CatalogModel("deepseek", "v4", "Synthetic V4", true,
            listOf(ReasoningEffort("low", "Low"), ReasoningEffort("high", "High")), defaultEffort = "high"),
    ))
    private val capabilities = MobileCapabilities(true, true, false, true, false, false, false, false,
        models = true, createModelSelection = true, teamMode = true, deliverables = true)

    @Test fun `choosing a model with reasoning shows effort choices and returns the full selection`() {
        var chosen: ModelSelection? = null
        compose.setContent { MaterialTheme {
            ModelSheet(catalog = catalog, current = null, loading = false, failed = false, busy = false, imagesNeeded = false,
                onRetry = {}, onDismiss = {}, onSelect = { chosen = it })
        } }
        compose.onNodeWithTag("model_v4").performClick()
        compose.onNodeWithTag("model_effort_picker").assertExists()
        compose.onNodeWithTag("effort_default").assertExists()
        compose.onNodeWithTag("effort_high").performClick()
        compose.runOnIdle { assertEquals(ModelSelection("deepseek", "v4", "high"), chosen) }
    }

    @Test fun `active model row shows its current effort`() {
        compose.setContent { MaterialTheme {
            ModelSheet(catalog = catalog, current = ModelSelection("deepseek", "v4", "low"), loading = false, failed = false,
                busy = false, imagesNeeded = false, onRetry = {}, onDismiss = {}, onSelect = {})
        } }
        compose.onNodeWithText("Synthetic V4 (Low)").assertIsDisplayed()
    }

    @Test fun `existing chat model sheet toggles Agent teamwork`() {
        var enabled: Boolean? = null
        compose.setContent { MaterialTheme {
            ModelSheet(catalog = catalog, current = null, loading = false, failed = false, busy = false, imagesNeeded = false,
                onRetry = {}, onDismiss = {}, teamMode = false, onTeamMode = { enabled = it }, onSelect = {})
        } }
        compose.onNodeWithTag("model_team_toggle").performClick()
        compose.runOnIdle { assertEquals(true, enabled) }
    }

    @Test fun `new chat passes agent mode model and effort to create`() {
        var created: Created? = null
        val state = MobileState(paired = true, connection = ConnectionState.ONLINE, capabilities = capabilities,
            workspaces = listOf(Workspace("w", "Synthetic", true)), presets = listOf(Preset("standard", "Standard")))
        compose.setContent { MaterialTheme { NewChatSheet(state, null, {}, { w, p, s, t -> created = Created(w, p, s, t) },
            task = "Synthetic task", onTask = {}, catalog = catalog) } }
        compose.onNodeWithTag("preset_standard").performClick()
        compose.onNodeWithTag("new_chat_model_picker").performScrollTo().performClick()
        compose.onNodeWithTag("model_v4").performClick()
        compose.onNodeWithTag("effort_low").performClick()
        compose.onNodeWithTag("create_chat").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(Created("w", "standard", ModelSelection("deepseek", "v4", "low"), false), created) }
    }

    @Test fun `new chat sends Agent teamwork when enabled`() {
        var created: Created? = null
        val state = MobileState(paired = true, connection = ConnectionState.ONLINE, capabilities = capabilities,
            workspaces = listOf(Workspace("w", "Synthetic", true)))
        compose.setContent { MaterialTheme { NewChatSheet(state, null, {}, { w, p, s, t -> created = Created(w, p, s, t) },
            task = "Synthetic task", onTask = {}) } }
        compose.onNodeWithTag("new_chat_team_toggle").performScrollTo().performClick()
        compose.onNodeWithTag("create_chat").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(Created("w", null, null, true), created) }
    }

    @Test fun `new chat hides Agent teamwork on an old host`() {
        val state = MobileState(paired = true, connection = ConnectionState.ONLINE, capabilities = capabilities.copy(teamMode = false),
            workspaces = listOf(Workspace("w", "Synthetic", true)))
        compose.setContent { MaterialTheme { NewChatSheet(state, null, {}, { _, _, _, _ -> }, task = "Synthetic task", onTask = {}) } }
        compose.onNodeWithTag("new_chat_team_toggle").assertDoesNotExist()
    }
}
