package dev.dshmobile.app.ui.chat

/**
 * Keeps questions that can still be acted on (pending on the host or carrying a local answer draft)
 * and resolved questions this screen already saw pending, so their read-only receipt can remain.
 * Resolved history that predates this screen visit is not surfaced: without its original question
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
