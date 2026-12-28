package dev.dshmobile.app.ui

import dev.dshmobile.app.data.CreateAcceptance
import dev.dshmobile.app.data.Invitation
import dev.dshmobile.app.data.MobileRepository
import dev.dshmobile.app.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.RuntimeEnvironment

/** A repository that only holds state: enough to show a screen without a host. */
internal class StaticRepository(initial: MobileState) : MobileRepository {
    override val state = MutableStateFlow(initial)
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
}

internal fun withViewModel(repository: MobileRepository, test: (MobileViewModel) -> Unit) {
    val model = MobileViewModel(RuntimeEnvironment.getApplication()) { repository }
    try { test(model) } finally { androidx.lifecycle.ViewModelStore().apply { put("vm", model); clear() } }
}

/** Synthetic one-message chat for a ready, paired phone. */
internal fun chatState(message: String, capabilities: MobileCapabilities = MobileCapabilities(true, true, false, false, false, false, false, false),
    model: SessionModel? = null, statistics: SessionStatistics? = null) = MobileState(
    paired = true, connection = ConnectionState.ONLINE, capabilities = capabilities,
    workspaces = listOf(Workspace("w", "Synthetic", true)),
    snapshot = SessionSnapshot(SessionSummary("chat", "Synthetic chat", "w", 1, false, true),
        listOf(ChatMessage("message", "assistant", message, 1)), 1, false, "idle", model = model, statistics = statistics),
)

internal fun renderActivity(activity: android.app.Activity, name: String) {
    val output = System.getenv("DSH_ANDROID_RENDER_DIR") ?: return
    val view = activity.window.decorView
    val image = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
    view.draw(android.graphics.Canvas(image))
    java.io.File(output, "$name.png").outputStream().use { image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
}
