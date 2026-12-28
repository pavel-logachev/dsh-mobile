package dev.dshmobile.app.ui.chat

import dev.dshmobile.app.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class QuestionRetentionTest {
    @Test fun `resolved questions without a draft are released`() {
        assertEquals(setOf("b", "c"), retainedQuestionIds(setOf("c"), setOf("b"), listOf("a", "b", "c")))
    }

    @Test fun `pending questions survive the limit`() {
        assertEquals(setOf("a", "b", "c"), retainedQuestionIds(setOf("a", "b", "c"), emptySet(), listOf("a", "b", "c"), limit = 2))
    }

    @Test fun `optional entries are trimmed oldest first`() {
        assertEquals(setOf("c", "d"), retainedQuestionIds(setOf("d"), setOf("c"), listOf("a", "b", "c", "d"), limit = 2))
    }

    @Test fun `resolved history is retained only for questions observed pending here`() {
        assertEquals(setOf("a", "b"), retainedQuestionIds(emptySet(), emptySet(), listOf("a", "b", "c"), resolvedIds = setOf("a", "b", "d")))
    }

    private fun question(id: String) = PendingQuestion(id, "open", listOf(QuestionItem("q", "Question $id")))
    private fun snapshot(session: String, pending: List<String> = emptyList(), resolved: List<String> = emptyList()) = SessionSnapshot(
        SessionSummary(session, "Synthetic", "w", 1, false, true), emptyList(), 1, false, "idle",
        pendingQuestions = pending.map(::question), resolvedQuestions = resolved.map { ResolvedQuestion(it, "answered", emptyList()) })
    private fun SeenQuestions.ids(session: String) = of(session).map { it.callId }

    @Test fun `seen questions stay with their own chat and keep the order they were asked in`() {
        val seen = SeenQuestions()
        seen.observe(snapshot("one", pending = listOf("b")), emptySet())
        seen.observe(snapshot("one", pending = listOf("a"), resolved = listOf("old", "b")), emptySet())
        seen.observe(snapshot("two", pending = listOf("c")), emptySet())
        seen.observe(snapshot("one", resolved = listOf("old", "a", "b")), emptySet())
        assertEquals(listOf("b", "a"), seen.ids("one"))
        assertEquals(listOf("c"), seen.ids("two"))
        seen.observe(snapshot("two"), emptySet())
        assertEquals("Neither pending, answered nor drafted", emptyList<String>(), seen.ids("two"))
        seen.clear()
        assertEquals(emptyList<String>(), seen.ids("one"))
    }

    @Test fun `an unsent answer draft keeps its question`() {
        val seen = SeenQuestions()
        seen.observe(snapshot("one", pending = listOf("a")), emptySet())
        seen.observe(snapshot("one"), setOf(questionDraftKey("one", "a")))
        assertEquals(listOf("a"), seen.ids("one"))
        seen.observe(snapshot("one"), setOf(questionDraftKey("two", "a")))
        assertEquals(emptyList<String>(), seen.ids("one"))
    }

    @Test fun `both the questions of a chat and the number of chats are bounded`() {
        val seen = SeenQuestions(sessionLimit = 2)
        val ids = (1..40).map { "q$it" }
        ids.forEachIndexed { index, id -> seen.observe(snapshot("one", pending = listOf(id), resolved = ids.take(index)), emptySet()) }
        assertEquals(ids.takeLast(32), seen.ids("one"))
        listOf("two", "three").forEach { seen.observe(snapshot(it, pending = listOf("x")), emptySet()) }
        assertEquals("The oldest chat is released first", emptyList<String>(), seen.ids("one"))
        assertEquals(listOf("x"), seen.ids("three"))
    }
}
