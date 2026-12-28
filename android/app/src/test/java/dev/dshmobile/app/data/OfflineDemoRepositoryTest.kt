package dev.dshmobile.app.data

import androidx.test.core.app.ApplicationProvider
import dev.dshmobile.app.model.AnswerItem
import dev.dshmobile.app.model.ConnectionState
import dev.dshmobile.app.model.ModelSelection
import dev.dshmobile.app.model.QuestionAnswer
import dev.dshmobile.app.model.SessionModel
import dev.dshmobile.app.model.validNewChatModelSelection
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfflineDemoRepositoryTest {
    @Test
    fun demoProvidesInteractiveWorkspacesQuestionsAndExit() = runTest {
        var exited = false
        val repo = OfflineDemoRepository(ApplicationProvider.getApplicationContext(), backgroundScope) { exited = true }
        val initial = repo.state.value
        assertTrue(initial.paired)
        assertTrue(initial.demo)
        assertEquals(ConnectionState.ONLINE, initial.connection)
        assertTrue(initial.workspaces.size >= 3)
        assertTrue(initial.sessions.size >= 4)
        // Every sample chat shows plausible readings, and no invented cost.
        for (chat in initial.sessions) {
            repo.selectSession(chat.id)
            val statistics = requireNotNull(repo.state.value.snapshot!!.statistics)
            assertEquals(statistics, statistics.checked())
            assertTrue(statistics.contextPressure!!.projectedTokens!! < statistics.contextPressure!!.contextWindow!!)
            assertEquals(null, statistics.sessionCost)
        }

        // Open question chat and submit an answer.
        repo.selectSession("demo-chat-question")
        val questionSnap = repo.state.value.snapshot
        assertNotNull(questionSnap)
        assertEquals(1, questionSnap!!.pendingQuestions.size)
        repo.answer("demo-q-1", QuestionAnswer(listOf(AnswerItem("lib", listOf("date-fns")))))
        assertTrue(repo.state.value.snapshot!!.pendingQuestions.isEmpty())
        assertEquals("idle", repo.state.value.snapshot!!.activity)

        // Rename and select model.
        repo.rename("Обновленный чат")
        assertEquals("Обновленный чат", repo.state.value.snapshot!!.session.title)
        repo.selectModel(ModelSelection("anthropic", "claude-sonnet"))
        assertEquals("claude-sonnet", repo.state.value.snapshot!!.model!!.id)

        // Create a new chat and exit demo.
        repo.createSession("demo-app", null, "req-demo-1")
        assertEquals("req-demo-1", repo.acceptedCreate.value?.requestId)
        assertFalse(exited)
        repo.forget()
        assertTrue(exited)
    }

    @Test
    fun newChatKeepsItsChosenModelAndEffortAndGetsStatisticsAfterTheFirstReply() = runTest {
        val repo = OfflineDemoRepository(ApplicationProvider.getApplicationContext(), backgroundScope) {}
        val capabilities = requireNotNull(repo.state.value.capabilities)
        assertTrue(capabilities.models && capabilities.createModelSelection && capabilities.sessionModelSelection)
        val catalog = repo.models()
        val chosen = ModelSelection("deepseek-official", "deepseek-v4-pro", "max")
        assertTrue(validNewChatModelSelection(catalog, chosen))
        assertTrue(validNewChatModelSelection(catalog, catalog.default))
        val seeded = repo.state.value.sessions.first().model

        repo.createSessionWithSelection("demo-app", null, "req-demo-2", chosen)
        assertEquals(SessionModel("deepseek-official", "deepseek-v4-pro", "max"), repo.state.value.snapshot!!.model)
        assertEquals(null, repo.state.value.snapshot!!.statistics)
        repo.sendMessage("Synthetic task")
        advanceTimeBy(2_000)
        val answered = repo.state.value.snapshot!!
        assertEquals("idle", answered.activity)
        assertEquals("deepseek-v4-pro", answered.model!!.id)
        assertNotNull(answered.statistics)

        // The choice stays in that chat: another new chat starts with the demo default.
        repo.createSession("demo-app", null, "req-demo-3")
        assertEquals(seeded, repo.state.value.snapshot!!.model)
    }
}
