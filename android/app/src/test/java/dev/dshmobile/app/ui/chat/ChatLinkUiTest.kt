package dev.dshmobile.app.ui.chat

import android.content.ActivityNotFoundException
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.dshmobile.app.ui.StaticRepository
import dev.dshmobile.app.ui.chatState
import dev.dshmobile.app.ui.renderActivity
import dev.dshmobile.app.ui.MobileTheme
import dev.dshmobile.app.ui.withViewModel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w400dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ChatLinkUiTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val opened = mutableListOf<String>()

    private fun chat(message: String, open: (String) -> Unit = { opened += it }, test: () -> Unit) {
        val repo = StaticRepository(chatState(message))
        withViewModel(repo) { vm ->
            compose.setContent { MobileTheme { CompositionLocalProvider(LocalUriHandler provides object : UriHandler { override fun openUri(uri: String) = open(uri) }) {
                ChatScreen(repo.state.collectAsState().value, vm, "chat", {}, {})
            } } }
            test()
        }
    }
    private fun tap(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).performTouchInput { click(androidx.compose.ui.geometry.Offset(8f, centerY)) }

    @Test fun `a tap opens web and mail links in every kind of block`() = chat(
        "# [Heading](https://example.invalid/h)\n\n[Paragraph](https://example.invalid/p)\n\n- [Item](http://example.invalid/i)\n\n> [Quote](mailto:a@example.invalid)\n\n| Name | Link |\n| --- | --- |\n| x | [Cell](https://example.invalid/c) |\n\nhttps://example.invalid/bare") {
        compose.runOnIdle { renderActivity(compose.activity, "chat-links") }
        listOf("Heading", "Paragraph", "Item", "Quote", "Cell", "https://example.invalid/bare").forEach(::tap)
        compose.runOnIdle { assertEquals(listOf("https://example.invalid/h", "https://example.invalid/p", "http://example.invalid/i", "mailto:a@example.invalid",
            "https://example.invalid/c", "https://example.invalid/bare"), opened) }
    }

    @Test fun `words beside a wrapped link do not open it`() = chat(
        "Read this introduction: [documentation that is long enough to continue on the second line](https://example.invalid/doc) and nothing else after it.") {
        val node = compose.onNodeWithText("Read this introduction", substring = true, useUnmergedTree = true)
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        val layout = layouts.single(); val text = layout.layoutInput.text.text
        fun tapWord(word: String) = node.performTouchInput { click(layout.getBoundingBox(text.indexOf(word) + 1).center) }
        assertNotEquals("The link must wrap", layout.getLineForOffset(text.indexOf("documentation")), layout.getLineForOffset(text.indexOf("second")))
        tapWord("Read"); tapWord("nothing")
        compose.runOnIdle { assertEquals("Plain words share the rectangle of the link", emptyList<String>(), opened) }
        tapWord("documentation"); tapWord("second")
        compose.runOnIdle { assertEquals(List(2) { "https://example.invalid/doc" }, opened) }
        // TalkBack opens the focused link without a finger on the text.
        compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasText("Read this introduction", substring = true)), useUnmergedTree = true)
            .onFirst().performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(3, opened.size) }
    }

    @Test fun `a long press on a link opens the message menu and not the link`() = chat("[Site](https://example.invalid)") {
        compose.onNodeWithText("Site", useUnmergedTree = true).performTouchInput { longClick(androidx.compose.ui.geometry.Offset(8f, centerY)) }
        compose.onNodeWithText("Copy as text").assertExists()
        compose.runOnIdle { assertEquals(emptyList<String>(), opened) }
    }

    @Test fun `unsafe and local destinations never reach the system`() = chat(
        "[Script](javascript:alert)\n\n[Intent](intent://x#Intent;end)\n\n[Content](content://x/y)\n\n[File](file:///sdcard/x)\n\n[Local](C:/docs/README.md)") {
        listOf("Script", "Intent", "Content", "File", "Local").forEach(::tap)
        compose.runOnIdle { assertEquals(emptyList<String>(), opened) }
    }

    @Test fun `a phone without a browser shows a message instead of crashing`() = chat("[Site](https://example.invalid)",
        open = { throw IllegalArgumentException("Can't open", ActivityNotFoundException()) }) {
        tap("Site")
        compose.onNodeWithText("No app can open this link.").assertIsDisplayed()
    }

    @Test fun `ordinary taps do nothing while a long press opens the message menu`() = chat("Plain synthetic answer") {
        val message = compose.onNodeWithTag("message:message")
        val config = message.fetchSemanticsNode().config
        assertNull("An ordinary tap has no action, so it cannot ripple", config.getOrNull(SemanticsActions.OnClick))
        assertEquals("TalkBack can still open the menu", "Message actions", config.getOrNull(SemanticsActions.OnLongClick)?.label)
        assertEquals(3, config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.CustomActions)?.size)
        compose.onNodeWithText("Plain synthetic answer", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText("Copy as text").assertDoesNotExist()
        compose.onNodeWithText("Plain synthetic answer", useUnmergedTree = true).performTouchInput { longClick() }
        compose.onNodeWithText("Copy as text").assertExists()
        assertNotNull(config.getOrNull(SemanticsProperties.Text))
    }
}
