package dev.dshmobile.app.ui.chat

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.dshmobile.app.data.CreateAcceptance
import dev.dshmobile.app.data.Invitation
import dev.dshmobile.app.data.MobileRepository
import dev.dshmobile.app.model.*
import dev.dshmobile.app.ui.MobileViewModel
import dev.dshmobile.app.ui.markdown.MarkdownContent
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS-w400dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatLinkUiTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun `markdown link click reaches the opener and unsafe links stay inert`() {
        var opened: String? = null
        compose.setContent { MaterialTheme {
            MarkdownContent("[README](C:/docs/README.md)", onCopy = {}, selectable = false, onOpenLink = { opened = it })
        } }
        compose.onNodeWithText("README").performTouchInput { click() }
        compose.runOnIdle { assertEquals("C:/docs/README.md", opened) }
    }

    private class Repo : MobileRepository {
        var requestedPath: String? = null
        override val state = MutableStateFlow(MobileState(
            paired = true, connection = ConnectionState.ONLINE,
            capabilities = MobileCapabilities(true, true, false, false, false, false, false, false, localFiles = true),
            workspaces = listOf(Workspace("w", "Synthetic", true)),
            snapshot = SessionSnapshot(
                SessionSummary("chat", "Synthetic links", "w", 1, false, true),
                listOf(ChatMessage("message", "assistant", "[README](C:/docs/README.md)", 1)), 1, false, "idle",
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
        override suspend fun localFile(sessionId: String, path: String): LocalFileContent {
            assertEquals("chat", sessionId); requestedPath = path
            return LocalFileContent("README.md", "# Synthetic heading\n\nBody", 3, true, 29)
        }
    }

    @Test fun `chat local link opens the in-app markdown reader`() {
        val repo = Repo()
        val vm = MobileViewModel(RuntimeEnvironment.getApplication()) { repo }
        try {
            val initial = repo.state.value
            compose.setContent { MaterialTheme { ChatScreen(initial, vm, "chat", {}, {}) } }
            compose.onNodeWithText("README").performTouchInput { click() }
            compose.waitUntil(5_000) { repo.requestedPath == "C:/docs/README.md" }
            compose.onNodeWithTag("file_viewer_markdown_body").assertExists()
            compose.onNodeWithText("Synthetic heading").assertExists()
            compose.onNodeWithTag("deliverable_close").performClick()
            compose.onNodeWithTag("file_viewer_markdown_body").assertDoesNotExist()
        } finally {
            androidx.lifecycle.ViewModelStore().apply { put("vm", vm); clear() }
        }
    }
}
