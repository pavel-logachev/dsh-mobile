package dev.dshmobile.app.ui.chat

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import dev.dshmobile.app.model.DeliverableContent
import dev.dshmobile.app.model.PresentedDeliverable
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DeliverableFileViewerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun `markdown deliverable opens in md reader and can switch to code view`() {
        val content = DeliverableContent("1:0", "README.md", "Synthetic description",
            "# Synthetic heading\n\nA paragraph with `inline` code.\n\n```kotlin\nfun main() = Unit\n```", 7, eof = true, bytes = 96)
        compose.setContent { MaterialTheme { DeliverableViewerContent(content) {} } }
        compose.onNodeWithTag("file_viewer_markdown_body").assertExists()
        compose.onNodeWithTag("file_viewer_code").performClick()
        compose.onNodeWithTag("file_viewer_code_body").assertExists()
        compose.onNodeWithTag("file_viewer_markdown_body").assertDoesNotExist()
        compose.onNodeWithTag("file_viewer_markdown").performClick()
        compose.onNodeWithTag("file_viewer_markdown_body").assertExists()
    }

    @Test fun `presented file card opens with its opaque id and visible metadata`() {
        var opened: PresentedDeliverable? = null
        val file = PresentedDeliverable("1:0", "README.md", "Synthetic description")
        compose.setContent { MaterialTheme { PresentedFileList(listOf(file)) { opened = it } } }
        compose.onNodeWithTag("deliverable_1:0").performClick()
        compose.runOnIdle { assertEquals(file, opened) }
    }

    @Test fun `plain text deliverable opens directly in code view with partial-file notice`() {
        val content = DeliverableContent("2:0", "notes.txt", null, "first line\nsecond line", 2, eof = false, bytes = 128)
        compose.setContent { MaterialTheme { DeliverableViewerContent(content) {} } }
        compose.onNodeWithTag("file_viewer_code_body").assertExists()
        compose.onNodeWithTag("file_viewer_markdown").assertDoesNotExist()
        compose.onNodeWithTag("file_viewer_partial").assertExists()
    }
}
