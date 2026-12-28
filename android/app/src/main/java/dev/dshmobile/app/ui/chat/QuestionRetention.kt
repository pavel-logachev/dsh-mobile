package dev.dshmobile.app.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.dshmobile.app.model.PendingQuestion
import dev.dshmobile.app.model.SessionSnapshot
import dev.dshmobile.app.model.questionDraftKey

/**
 * Questions this app process has shown as pending, by chat, in the order they were asked. The view model owns it, so
 * the receipt of a fresh answer survives rotation and Activity recreation. Memory only; both levels are bounded.
 */
internal class SeenQuestions(private val sessionLimit: Int = 16) {
    private var bySession by mutableStateOf<Map<String, List<PendingQuestion>>>(emptyMap())

    fun of(sessionId: String?): List<PendingQuestion> = sessionId?.let { bySession[it] }.orEmpty()

    fun observe(snapshot: SessionSnapshot, answerDrafts: Set<String>) {
        val sessionId = snapshot.session.id
        val before = of(sessionId)
        // A pending question is re-read from the host: its text or state may have changed.
        val known = LinkedHashMap<String, PendingQuestion>()
        before.forEach { known[it.callId] = it }
        snapshot.pendingQuestions.forEach { known[it.callId] = it }
        val kept = retainedQuestionIds(
            pendingIds = snapshot.pendingQuestions.mapTo(HashSet()) { it.callId },
            draftIds = known.keys.filterTo(HashSet()) { questionDraftKey(sessionId, it) in answerDrafts },
            existing = known.keys.toList(),
            resolvedIds = snapshot.resolvedQuestions.orEmpty().mapTo(HashSet()) { it.callId },
        )
        val after = known.values.filter { it.callId in kept }
        if (after == before) return
        val next = LinkedHashMap(bySession)
        next.remove(sessionId)
        if (after.isNotEmpty()) next[sessionId] = after
        while (next.size > sessionLimit) next.remove(next.keys.first())
        bySession = next
    }

    fun clear() { bySession = emptyMap() }
}

/**
 * Keeps questions that can still be acted on (pending on the host or carrying a local answer draft)
 * and resolved questions already seen pending here, so their read-only receipt can remain.
 * Resolved history that was never seen pending is not surfaced: without its original question
 * an old "Answer: …" line at the bottom of the transcript is misleading. Pending entries are never
 * dropped by the limit.
 */
internal fun retainedQuestionIds(
    pendingIds: Set<String>,
    draftIds: Set<String>,
    existing: List<String>,
    limit: Int = 32,
    resolvedIds: Set<String> = emptySet(),
): Set<String> {
    val kept = LinkedHashMap<String, Unit>()
    for (id in existing) if (id in pendingIds || id in draftIds || id in resolvedIds) kept[id] = Unit
    for (id in pendingIds) kept[id] = Unit
    while (kept.size > limit) {
        val removable = kept.keys.firstOrNull { it !in pendingIds } ?: break
        kept.remove(removable)
    }
    return kept.keys
}
