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
    private val catalog = ModelCatalog(listOf(
        CatalogModel("deepseek", "v4", "Synthetic V4", true,
            listOf(ReasoningEffort("low", "Low"), ReasoningEffort("high", "High")), defaultEffort = "high"),
    ))
    private val capabilities = MobileCapabilities(true, true, false, true, false, false, false, false,
        models = true, createModelSelection = true)

    @Test fun `choosing a model with reasoning shows effort choices and returns the full selection`() {
        var chosen: ModelSelection? = null
        compose.setContent { MaterialTheme { ModelSheet(catalog, null, false, false, false, false, {}, {}) { chosen = it } } }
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
        compose.onNodeWithTag("model_default").assertDoesNotExist()
        compose.onNodeWithTag("model_default_note").assertIsDisplayed()
    }

    private fun newChat(onCreate: (String, String?, ModelSelection?) -> Unit = { _, _, _ -> }) {
        val state = MobileState(paired = true, connection = ConnectionState.ONLINE, capabilities = capabilities, workspaces = listOf(Workspace("w", "Synthetic", true)))
        compose.setContent { MaterialTheme { NewChatSheet(state, null, {}, onCreate, task = "Synthetic task", onTask = {}, catalog = catalog) } }
    }

    @Test @Config(qualifiers = "ru-rRU-w360dp-h740dp") fun `Russian picker says before the choice that it changes the DSH default`() {
        newChat()
        compose.onNodeWithTag("model_default_note").assertDoesNotExist()
        compose.onNodeWithTag("new_chat_model_picker").performScrollTo().performClick()
        val note = "Выбор модели и усилий рассуждения меняет и модель по умолчанию в DSH на компьютере: с ней будут начинаться новые чаты."
        compose.onNodeWithText(note).assertIsDisplayed()
        compose.onNodeWithTag("model_v4").performClick()
        compose.onNodeWithText(note).assertIsDisplayed()
        compose.onNodeWithTag("effort_low").performClick()
        compose.onNodeWithText(note).performScrollTo().assertIsDisplayed()
    }

    @Test @Config(qualifiers = "en-rUS-w360dp-h740dp") fun `returning to the computer default sends no selection and drops the note`() {
        var created: Triple<String, String?, ModelSelection?>? = null
        newChat { w, p, s -> created = Triple(w, p, s) }
        compose.onNodeWithTag("new_chat_model_picker").performScrollTo().performClick()
        compose.onNodeWithText("also changes the default model in DSH on your computer", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("model_v4").performClick()
        compose.onNodeWithTag("effort_low").performClick()
        compose.onNodeWithTag("model_default_note").assertExists()
        compose.onNodeWithTag("new_chat_model_picker").performScrollTo().performClick()
        compose.onNodeWithTag("model_default").performClick()
        compose.onNodeWithTag("model_default_note").assertDoesNotExist()
        compose.onNodeWithTag("create_chat").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(Triple("w", null, null), created) }
    }

    @Test fun `new chat passes agent mode model and effort to create`() {
        var created: Triple<String, String?, ModelSelection?>? = null
        val state = MobileState(paired = true, connection = ConnectionState.ONLINE, capabilities = capabilities,
            workspaces = listOf(Workspace("w", "Synthetic", true)), presets = listOf(Preset("standard", "Standard")))
        compose.setContent { MaterialTheme { NewChatSheet(state, null, {}, { w, p, s -> created = Triple(w, p, s) },
            task = "Synthetic task", onTask = {}, catalog = catalog) } }
        compose.onNodeWithTag("preset_standard").performClick()
        compose.onNodeWithTag("new_chat_model_picker").performScrollTo().performClick()
        compose.onNodeWithTag("model_v4").performClick()
        compose.onNodeWithTag("effort_low").performClick()
        compose.onNodeWithTag("create_chat").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(Triple("w", "standard", ModelSelection("deepseek", "v4", "low")), created) }
    }
}
