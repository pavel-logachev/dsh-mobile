package dev.dshmobile.app.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import dev.dshmobile.app.R
import dev.dshmobile.app.data.OfflineDemoRepository
import dev.dshmobile.app.model.MobileState
import dev.dshmobile.app.ui.chat.ChatScreen
import dev.dshmobile.app.ui.components.ConnectionDetails
import dev.dshmobile.app.ui.components.canCreate
import dev.dshmobile.app.ui.components.PendingDelivery
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import dev.dshmobile.app.ui.home.ChatListScreen
import dev.dshmobile.app.ui.newchat.NewChatSheet
import dev.dshmobile.app.ui.pairing.PairingScreen
import dev.dshmobile.app.ui.settings.SettingsScreen
import dev.dshmobile.app.ui.theme.LocalMotionEnabled
import dev.dshmobile.app.ui.theme.Motion
import androidx.compose.animation.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException

/** Keeps the running demo across a rotation. A new start or another app language begins with fresh samples. */
internal class OfflineDemoHolder : ViewModel() {
    private val store = ViewModelStore()
    private var language: String? = null
    private var exit: () -> Unit = {}
    fun model(app: android.app.Application, onExit: () -> Unit): MobileViewModel {
        exit = onExit // The screen that receives the exit is replaced on every rotation.
        val current = app.resources.configuration.locales[0]?.language.orEmpty()
        if (language != current) { stop(); language = current }
        return ViewModelProvider(store, viewModelFactory {
            initializer { MobileViewModel(app) { scope -> OfflineDemoRepository(app, scope) { exit() } } }
        })[MobileViewModel::class.java]
    }
    fun stop() { language = null; store.clear() }
    override fun onCleared() = stop()
}

@Composable
fun MobileApp(model: MobileViewModel) {
    var offlineDemo by rememberSaveable { mutableStateOf(false) }
    val app = LocalContext.current.applicationContext as? android.app.Application
    val demo: OfflineDemoHolder = viewModel()
    val demoModel = if (offlineDemo && app != null) demo.model(app) { offlineDemo = false } else null
    LaunchedEffect(offlineDemo) { if (!offlineDemo) demo.stop() }
    val activeModel = demoModel ?: model
    val state by activeModel.state.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, activeModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> activeModel.foreground(true)
                Lifecycle.Event.ON_STOP -> activeModel.foreground(false)
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        activeModel.foreground(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose { owner.lifecycle.removeObserver(observer); activeModel.foreground(false) }
    }
    if (!state.paired) {
        PairingScreen(state, activeModel, onDemo = if (app != null) ({ offlineDemo = true }) else null)
    } else {
        key(offlineDemo) {
            PairedApp(
                state,
                activeModel,
                onStartDemo = if (!offlineDemo && app != null) ({ offlineDemo = true }) else null,
                onExitDemo = if (offlineDemo) ({ offlineDemo = false }) else null,
            )
        }
    }
}

@Composable
private fun PairedApp(
    state: MobileState,
    model: MobileViewModel,
    onStartDemo: (() -> Unit)? = null,
    onExitDemo: (() -> Unit)? = null,
) {
    var route by rememberSaveable { mutableStateOf("home") }
    var previousRoute by rememberSaveable { mutableStateOf("home") }
    var sessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var project by rememberSaveable { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf("") }
    var newChat by rememberSaveable { mutableStateOf(false) }
    var connection by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var beforeCreate by rememberSaveable { mutableStateOf<String?>(null) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    val motion = LocalMotionEnabled.current
    val savedScreens = rememberSaveableStateHolder()
    VisibleChatEffect(sessionId.takeIf { route == "chat" && !newChat && !connection })
    // Home owns no chat stream/history projection; a restored chat resumes its read explicitly.
    LaunchedEffect(route) { if (route == "home") model.leaveSession() }
    LaunchedEffect(route, sessionId, state.connection, state.busy, state.observingSession, model.interactionBlocked, state.error) {
        if (model.notificationChat == null && route == "chat" && sessionId != null && chatNeedsSelection(sessionId!!, state, model.interactionBlocked))
            model.selectSession(sessionId!!)
    }
    fun openSettings() {
        // Repeated taps/intents must not replace the return destination with settings itself.
        if (route != "settings") { previousRoute = route; route = "settings" }
    }
    fun goBack() {
        model.cancelNotificationNavigation()
        if (route == "chat") model.leaveSession()
        route = if (route == "settings" && previousRoute != "settings") previousRoute else "home"
    }
    LaunchedEffect(model.notificationRevision) {
        val target = model.notificationChat
        if (target != null) {
            // Local validated intent opens the target immediately, even while metadata/history
            // is offline or busy. Fresh data still gates every action, not route admission.
            sessionId = target; route = "chat"
            dev.dshmobile.app.data.notificationTrace("target_route_chat")
            model.selectNotificationChat(target)
        }
    }
    LaunchedEffect(model.notificationChat, model.notificationSelecting, state.snapshot, state.busy, state.observingSession, state.snapshotStale, state.error) {
        model.notificationChat?.let { model.consumeNotificationChat(it) }
    }
    LaunchedEffect(model.notificationChatList) {
        if (model.notificationChatList) { route = "home"; sessionId = null; project = null; search = ""; model.consumeNotificationChatList() }
    }
    LaunchedEffect(model.notificationSettings) {
        if (model.notificationSettings) { openSettings(); model.consumeNotificationSettings() }
    }
    // Native predictive Back commits only on completion; a canceled gesture keeps the screen.
    PredictiveBackHandler(enabled = route != "home" && !newChat && !connection) { events ->
        try { events.collect { backProgress = it.progress }; goBack() }
        catch (_: CancellationException) { /* Canceled gesture: no navigation. */ }
        finally { backProgress = 0f }
    }
    LaunchedEffect(state.snapshot?.session?.id, state.busy, model.interactionBlocked, state.error) {
        if (creating && state.snapshot?.session?.id != null && state.snapshot.session.id != beforeCreate) {
            sessionId = state.snapshot.session.id; route = "chat"; creating = false
        } else if (creating && !state.busy && !model.interactionBlocked && state.error != null) creating = false
    }
    LaunchedEffect(state.workspaces) { if (project != null && state.workspaces.isNotEmpty() && state.workspaces.none { it.id == project }) project = null }
    Box(Modifier.fillMaxSize().graphicsLayer {
        if (motion) { scaleX = 1f - backProgress * 0.025f; scaleY = 1f - backProgress * 0.025f; alpha = 1f - backProgress * 0.1f }
    }) {
        // Shared-axis transition between the three screens; depth decides the direction. The leaving
        // screen keeps the last state it showed, so it never flashes an empty or unavailable layout.
        AnimatedContent(targetState = Screen(route, sessionId),
            modifier = Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background), transitionSpec = { screenTransition(initialState, targetState, motion) },
            contentKey = { if (it.route == "chat") "chat:${it.sessionId}" else it.route }, label = "screen") { screen ->
        val leaving = transition.targetState == EnterExitState.PostExit
        val held = remember { arrayOf(state) }
        if (!leaving) held[0] = state
        val state = held[0]
        when (screen.route) {
            "settings" -> SettingsScreen(state, model, onBack = ::goBack, onStartDemo = onStartDemo, onExitDemo = onExitDemo)
            "chat" -> savedScreens.SaveableStateProvider("chat:${screen.sessionId}") {
                val sessionId = screen.sessionId
                val targetState = sessionId?.let { notificationRouteState(it, state, model.notificationChat == it) } ?: state
                ChatScreen(targetState, model, sessionId, onBack = ::goBack, onConnection = { connection = true })
            }
            else -> savedScreens.SaveableStateProvider("home") {
                ChatListScreen(state, search, { search = it }, project, { project = it },
                    onSelect = { id ->
                        model.cancelNotificationNavigation()
                        sessionId = id
                        model.selectSession(id) // Resume observation even for an instant cached reopen.
                        route = "chat"
                    },
                    onNewChat = { if (canCreate(state) && !model.interactionBlocked) newChat = true },
                    onSettings = ::openSettings, onConnection = { connection = true },
                    onRefresh = model::refresh, interactionBlocked = model.interactionBlocked,
                    pendingDelivery = { PendingDelivery(state, model, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) })
            }
        }
        }
    }
    if (newChat) NewChatSheet(state, preferredProject = project, task = model.newTaskText, onTask = model::editNewTask,
        catalog = model.modelCatalog, modelsLoading = model.modelsLoading, modelsFailed = model.modelsFailed,
        onLoadModels = model::loadModels, onRetryModels = model::loadModels,
        onDismiss = { newChat = false }, onCreate = { workspace, preset, selection ->
            newChat = false; beforeCreate = state.snapshot?.session?.id; creating = true
            model.createSession(workspace, preset, model.newTaskText, selection)
        })
    if (connection) ConnectionDetails(state, onDismiss = { connection = false }, onRefresh = model::refresh)
}

/** Only the foreground route owns visibility; outgoing AnimatedContent must not republish it. */
@Composable
private fun VisibleChatEffect(session: String?) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val token = remember { Any() }
    DisposableEffect(lifecycle, session, context) {
        fun publish() {
            dev.dshmobile.app.data.visibleChat.show(token,
                session.takeIf { lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }) { visible ->
                dev.dshmobile.app.data.cancelChatQuestionAlert(context, visible)
            }
        }
        val observer = LifecycleEventObserver { _, _ -> publish() }
        lifecycle.addObserver(observer)
        publish()
        onDispose {
            lifecycle.removeObserver(observer)
            dev.dshmobile.app.data.visibleChat.clear(token)
        }
    }
}

/** Navigation target as AnimatedContent state: the leaving chat keeps its own session id. */
@androidx.compose.runtime.Immutable
internal data class Screen(val route: String, val sessionId: String?)

private fun screenDepth(route: String) = when (route) { "home" -> 0; "chat" -> 1; else -> 2 }

/** Material shared X axis: a short slide (1/10 width) under a fade-through; instant without motion. */
internal fun screenTransition(from: Screen, to: Screen, motion: Boolean): ContentTransform {
    if (!motion) return EnterTransition.None togetherWith ExitTransition.None
    val forward = screenDepth(to.route) >= screenDepth(from.route)
    val enter = Motion.tween<androidx.compose.ui.unit.IntOffset>(Motion.Long, true)
    if (screenDepth(to.route) == screenDepth(from.route)) return fadeIn(Motion.tween(Motion.Medium, true)) togetherWith fadeOut(Motion.tween(Motion.Short, true))
    return (slideInHorizontally(enter) { width -> if (forward) width / 10 else -width / 10 } + fadeIn(Motion.tween(Motion.Medium, true, delay = 60))) togetherWith
        (slideOutHorizontally(enter) { width -> if (forward) -width / 10 else width / 10 } + fadeOut(Motion.tween(Motion.Short, true)))
}

/** Exhaustive known-key map; unknown content is never echoed into UI. */
internal fun safeErrorResource(key: String): Int = when (key) {
    "invitation_invalid" -> R.string.mobile_error_invitation_invalid
    "invitation_import_failed" -> R.string.mobile_error_invitation_import_failed
    "invitation_scan_unavailable" -> R.string.mobile_error_invitation_scan_unavailable
    "invitation_scan_failed" -> R.string.mobile_error_invitation_scan_failed
    "invitation_camera_denied" -> R.string.mobile_error_invitation_camera_denied
    "transport_not_allowed" -> R.string.mobile_error_transport_not_allowed
    "pin_required" -> R.string.mobile_error_pin_required
    "certificate_invalid" -> R.string.mobile_error_certificate_invalid
    "pairing_failed" -> R.string.mobile_error_pairing_failed
    "unauthorized" -> R.string.mobile_error_unauthorized
    "revoked" -> R.string.mobile_error_revoked
    "forbidden" -> R.string.mobile_error_forbidden
    "incompatible_protocol" -> R.string.mobile_error_incompatible_protocol
    "unsupported" -> R.string.mobile_error_unsupported
    "invalid_response" -> R.string.mobile_error_invalid_response
    "network_unavailable" -> R.string.mobile_error_network_unavailable
    "tls_failed" -> R.string.mobile_error_tls_failed
    "rate_limited" -> R.string.mobile_error_rate_limited
    "recovery_hold" -> R.string.mobile_error_recovery_hold
    "host_error" -> R.string.mobile_error_host_error
    "chat_unavailable" -> R.string.mobile_chat_unavailable_title
    "storage_failed" -> R.string.mobile_error_storage_failed
    "not_paired" -> R.string.mobile_error_not_paired
    "offline_no_send" -> R.string.mobile_error_offline_no_send
    "command_unresolved" -> R.string.mobile_error_command_unresolved
    "command_uncertain" -> R.string.mobile_error_command_uncertain
    "command_rejected" -> R.string.mobile_error_command_rejected
    "request_conflict" -> R.string.mobile_error_request_conflict
    "invalid_text" -> R.string.mobile_error_invalid_text
    "invalid_selection" -> R.string.mobile_error_invalid_selection
    else -> R.string.mobile_error_generic
}
