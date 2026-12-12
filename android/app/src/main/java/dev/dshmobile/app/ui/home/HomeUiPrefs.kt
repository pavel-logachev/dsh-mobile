package dev.dshmobile.app.ui.home

import android.content.Context
import androidx.core.content.edit

/**
 * Non-sensitive UI preferences for the chat list: pinned project IDs and per-chat last-seen timestamps
 * (used to surface subtle unread indicators when a finished reply arrives while away).
 */
internal class HomeUiPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("dsh_home_ui_prefs", Context.MODE_PRIVATE)

    fun pinnedProjects(): Set<String> = prefs.getStringSet(KEY_PINNED, emptySet()).orEmpty().toSet()

    fun togglePin(workspaceId: String): Set<String> {
        val current = pinnedProjects().toMutableSet()
        if (!current.add(workspaceId)) current.remove(workspaceId)
        prefs.edit { putStringSet(KEY_PINNED, current) }
        return current
    }

    fun lastSeen(sessionId: String): Long = prefs.getLong("$KEY_SEEN_PREFIX$sessionId", 0L)

    fun markSeen(sessionId: String, updatedAt: Long) {
        val existing = lastSeen(sessionId)
        if (updatedAt > existing) {
            prefs.edit { putLong("$KEY_SEEN_PREFIX$sessionId", updatedAt) }
        }
    }

    fun snapshotSeen(sessionIds: Collection<String>): Map<String, Long> =
        sessionIds.associateWith { lastSeen(it) }.filterValues { it > 0L }

    private companion object {
        const val KEY_PINNED = "pinned_projects"
        const val KEY_SEEN_PREFIX = "seen:"
    }
}
