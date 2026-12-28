package dev.dshmobile.app.data

import android.content.Context
import dev.dshmobile.app.R
import dev.dshmobile.app.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Self-contained offline interactive demo repository (zero network, zero persisted credentials).
 * Lets new users and app-store reviewers explore chats, syntax-highlighted code, agent questions,
 * model selection and offline voice dictation without pairing a desktop host first.
 */
internal class OfflineDemoRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onExit: () -> Unit,
) : MobileRepository {
    private val now = System.currentTimeMillis()
    private val russian = context.resources.configuration.locales[0]?.language?.startsWith("ru") == true

    private val demoWorkspaces = listOf(
        Workspace("demo-api", if (russian) "Портал API" else "API Portal", true),
        Workspace("demo-app", if (russian) "Мобильный клиент" else "Mobile Client", true),
        Workspace("demo-ops", if (russian) "Скрипты деплоя" else "Deploy Scripts", true),
    )

    private val demoPresets = listOf(
        Preset("preset-review", if (russian) "Ревью кода" else "Code review"),
        Preset("preset-fix", if (russian) "Быстрый фикс" else "Quick fix"),
    )

    /** Models and efforts as the official DeepSeek provider of DSH 0.4.0 lists them. */
    private val demoEfforts = listOf("Off", "Low", "High", "Max").map { ReasoningEffort(it.lowercase(), it) }
    private val demoCatalog = ModelCatalog(
        items = listOf(
            CatalogModel("deepseek-official", "deepseek-flash", "DeepSeek-V4.1-Flash", supportsImages = true, demoEfforts, "high"),
            CatalogModel("deepseek-official", "deepseek-v4-pro", "DeepSeek-V4-Pro", supportsImages = false, demoEfforts, "high"),
            CatalogModel("anthropic", "claude-sonnet", "Claude Sonnet", supportsImages = true),
        ),
        default = ModelSelection("deepseek-official", "deepseek-flash"),
    )

    private val demoCapabilities = MobileCapabilities(
        sessions = true,
        textPrompt = true,
        cancel = true,
        liveSnapshots = true,
        attachments = false,
        questions = true,
        approvals = false,
        push = false,
        promptOutcomes = false,
        questionSkip = true,
        fileDownload = false,
        steer = true,
        queue = true,
        rename = true,
        models = true,
        createModelSelection = true,
        sessionModelSelection = true,
        statistics = true,
    )

    private val snapshots = mutableMapOf<String, SessionSnapshot>()
    private val drafts = mutableMapOf<String, String>()
    private var currentSessionId: String? = null

    private val _acceptedCreate = MutableStateFlow<CreateAcceptance?>(null)
    override val acceptedCreate: StateFlow<CreateAcceptance?> = _acceptedCreate.asStateFlow()

    private val _state: MutableStateFlow<MobileState>
    override val state: StateFlow<MobileState>

    init {
        seedDemoChats()
        _state = MutableStateFlow(buildState())
        state = _state.asStateFlow()
    }

    /** Sample readings of the kinds an official DSH reports; cost needs a pricing plugin, so the demo shows none. */
    private fun demoStatistics(turns: Int, steps: Int, context: Long) = SessionStatistics(
        sessionStats = SessionStatsProjection(turns, steps, llmMs = steps * 9_400.0, toolMs = steps * 3_100.0,
            ttftMs = steps * 1_300.0, ttftSteps = steps, decodeMs = steps * 7_800.0, decodeTokens = steps * 420L),
        tokenUsage = TokenUsageProjection(uncachedInputTokens = context, cacheReadTokens = context * (steps - 1) * 3 / 5, cacheWriteTokens = 0, outputTokens = steps * 420L),
        contextPressure = ContextPressureProjection(pressureTokens = context, projectedTokens = context, contextWindow = 1_048_576),
    )

    private fun seedDemoChats() {
        val defaultModel = sessionModel(null)
        val s1 = SessionSummary(
            id = "demo-chat-question",
            title = if (russian) "Одна библиотека дат вместо двух" else "Consolidate date libraries",
            workspaceId = "demo-api",
            updatedAt = now - 3 * 60_000L,
            running = false,
            canExecute = true,
            model = defaultModel,
            waitingForAnswer = true,
        )
        snapshots[s1.id] = SessionSnapshot(
            session = s1,
            statistics = demoStatistics(1, 6, 64_200),
            messages = listOf(
                ChatMessage("m1", "user", if (russian) "Проверь, какие библиотеки дат используются в проекте, и предложи оставить одну." else "Check which date libraries are used across the repo and suggest consolidating to one.", now - 5 * 60_000L),
                ChatMessage("m2", "assistant", if (russian) "Нашел обе: **date-fns** используется в 14 модулях, **Day.js** – в 3. Прежде чем удалять одну из них, уточню у вас." else "Found both: **date-fns** is used in 14 modules and **Day.js** in 3. Before removing one, please confirm your preference.", now - 3 * 60_000L),
            ),
            cursor = 2L,
            hasMore = false,
            activity = "waiting",
            model = defaultModel,
            pendingQuestions = listOf(
                PendingQuestion(
                    callId = "demo-q-1",
                    state = "open",
                    questions = listOf(
                        QuestionItem(
                            id = "lib",
                            header = if (russian) "Библиотека дат" else "Date library",
                            question = if (russian) "Какую библиотеку оставить?" else "Which library should we keep?",
                            options = listOf(
                                QuestionOption("date-fns", if (russian) "Уже в 14 модулях, хорошо работает с tree-shaking" else "Already in 14 modules, clean tree-shaking", recommended = true),
                                QuestionOption("Day.js", if (russian) "Меньше бандл, но для часовых поясов нужны плагины" else "Smaller bundle, needs plugins for timezones"),
                                QuestionOption(if (russian) "Оставить обе" else "Keep both", if (russian) "Ничего не менять" else "No changes"),
                            ),
                            multiSelect = false,
                            allowFreeText = true,
                        ),
                    ),
                ),
            ),
        )

        val s2 = SessionSummary(
            id = "demo-chat-code",
            title = if (russian) "Редизайн подсветки кода и diff" else "Code highlighting and diff review",
            workspaceId = "demo-app",
            updatedAt = now - 14 * 60_000L,
            running = false,
            canExecute = true,
            model = defaultModel,
        )
        snapshots[s2.id] = SessionSnapshot(
            session = s2,
            statistics = demoStatistics(1, 14, 187_300),
            messages = listOf(
                ChatMessage("m21", "user", if (russian) "Покажи пример нового обработчика реконнекта и diff исправления." else "Show the reconnect handler fix and a clean diff.", now - 16 * 60_000L),
                ChatMessage(
                    id = "m22",
                    role = "assistant",
                    text = if (russian) {
                        """Заменил `scheduleAtFixedRate` на `scheduleWithFixedDelay`, чтобы после выхода телефона из Doze не возникал шторм тиков.

> Unit-тесты и проверка lintRelease прошли без ошибок.

```kotlin
// Безопасный цикл watchdog без накопления пропущенных тиков
internal class WatchdogScheduler(private val intervalMs: Long = 100L) {
    fun start(onTick: () -> Unit) {
        timer.scheduleWithFixedDelay({ onTick() }, intervalMs, intervalMs, TimeUnit.MILLISECONDS)
    }
}
```

```diff
- timer.scheduleAtFixedRate({ streams.forEach { it.tick() } }, 100, 100, TimeUnit.MILLISECONDS)
+ timer.scheduleWithFixedDelay({ streams.forEach { it.tick() } }, 100, 100, TimeUnit.MILLISECONDS)
```

| Проверка | Статус |
| --- | --- |
| Unit tests | PASS |
| Lint release | OK |

Подробнее о режиме сна: [документация Android](https://developer.android.com/training/monitoring-device-state/doze-standby)."""
                    } else {
                        """Replaced `scheduleAtFixedRate` with `scheduleWithFixedDelay` so waking from Doze never triggers a tick storm.

> Unit tests and release lint checks passed.

```kotlin
// Safe watchdog loop without catch-up bursts after sleep
internal class WatchdogScheduler(private val intervalMs: Long = 100L) {
    fun start(onTick: () -> Unit) {
        timer.scheduleWithFixedDelay({ onTick() }, intervalMs, intervalMs, TimeUnit.MILLISECONDS)
    }
}
```

```diff
- timer.scheduleAtFixedRate({ streams.forEach { it.tick() } }, 100, 100, TimeUnit.MILLISECONDS)
+ timer.scheduleWithFixedDelay({ streams.forEach { it.tick() } }, 100, 100, TimeUnit.MILLISECONDS)
```

| Check | Result |
| --- | --- |
| Unit tests | PASS |
| Lint release | OK |

More about Doze: [Android documentation](https://developer.android.com/training/monitoring-device-state/doze-standby)."""
                    },
                    createdAt = now - 14 * 60_000L,
                ),
            ),
            cursor = 2L,
            hasMore = false,
            activity = "idle",
            model = defaultModel,
        )

        val s3 = SessionSummary(
            id = "demo-chat-working",
            title = if (russian) "Кэш зависимостей в CI" else "CI dependency caching",
            workspaceId = "demo-ops",
            updatedAt = now - 60_000L,
            running = true,
            canExecute = true,
            runningSubagents = 1,
            model = defaultModel,
        )
        snapshots[s3.id] = SessionSnapshot(
            session = s3,
            statistics = demoStatistics(1, 9, 121_500),
            messages = listOf(
                ChatMessage("m31", "user", if (russian) "Ускорь сборку Gradle в CI и проверь кэш зависимостей." else "Speed up Gradle CI builds and audit dependency caching.", now - 4 * 60_000L),
                ChatMessage("m32", "assistant", if (russian) "Проверяю текущие шаги workflow и ключи кэша `gradle/actions/setup-gradle`." else "Inspecting the current workflow steps and `gradle/actions/setup-gradle` cache keys.", now - 60_000L),
            ),
            cursor = 2L,
            hasMore = false,
            activity = "running",
            activityDetail = ActivityDetail(turnStartedAt = now - 4 * 60_000L, tool = "bash"),
            pendingQueue = listOf(
                QueueItem("dq-1", if (russian) "Добавь проверку размера кэша в лог" else "Log the final cache size too", "queue"),
            ),
            model = defaultModel,
            runningSubagents = 1,
        )

        val s4 = SessionSummary(
            id = "demo-chat-yesterday",
            title = if (russian) "Лимит запросов для /auth" else "Rate limiting for /auth",
            workspaceId = "demo-api",
            updatedAt = now - 26 * 3600_000L,
            running = false,
            canExecute = true,
            model = defaultModel,
        )
        snapshots[s4.id] = SessionSnapshot(
            session = s4,
            statistics = demoStatistics(1, 11, 143_900),
            messages = listOf(
                ChatMessage("m41", "user", if (russian) "Настрой rate-limit 20 req/min на /auth/login." else "Configure a 20 req/min rate limit on /auth/login.", now - 26 * 3600_000L - 60_000L),
                ChatMessage("m42", "assistant", if (russian) "Готово. Добавил sliding-window лимитер (20 запросов/мин на IP) и покрыл тестами 429 + `Retry-After`." else "Done. Added a sliding-window limiter (20 req/min per IP) with unit tests covering 429 and `Retry-After`.", now - 26 * 3600_000L),
            ),
            cursor = 2L,
            hasMore = false,
            activity = "idle",
            model = defaultModel,
        )
    }

    private fun buildState(): MobileState {
        val ordered = snapshots.values.map { it.session }.sortedByDescending { it.updatedAt }
        val active = currentSessionId?.let { snapshots[it] }
        return MobileState(
            paired = true,
            hostName = context.getString(R.string.mobile_demo_host_name),
            capabilities = demoCapabilities,
            connection = ConnectionState.ONLINE,
            workspaces = demoWorkspaces,
            presets = demoPresets,
            sessions = ordered,
            snapshot = active,
            observingSession = active != null,
            draft = currentSessionId?.let { drafts[it] }.orEmpty(),
            lastSyncedAt = System.currentTimeMillis(),
            demo = true,
            draftsRestored = true,
        )
    }

    private fun publish() {
        _state.value = buildState()
    }

    override suspend fun restore() = publish()
    override suspend fun pair(invitationJson: String, deviceName: String) = Unit
    override suspend fun pair(invitation: Invitation, deviceName: String) = Unit
    override suspend fun refresh() = publish()

    override suspend fun selectSession(sessionId: String) {
        currentSessionId = sessionId
        publish()
    }

    override suspend fun leaveSession() {
        currentSessionId = null
        publish()
    }

    private fun sessionModel(selection: ModelSelection?) = (selection ?: demoCatalog.default!!).let { SessionModel(it.provider, it.model, it.reasoningEffort) }

    override suspend fun createSession(workspaceId: String, presetId: String?, requestId: String) =
        createSessionWithSelection(workspaceId, presetId, requestId, null)

    override suspend fun createSessionWithSelection(workspaceId: String, presetId: String?, requestId: String, selection: ModelSelection?) {
        val id = "demo-${UUID.randomUUID().toString().take(8)}"
        val summary = SessionSummary(
            id = id,
            title = if (russian) "Новая задача" else "New task",
            workspaceId = workspaceId,
            updatedAt = System.currentTimeMillis(),
            running = false,
            canExecute = true,
            model = sessionModel(selection),
        )
        snapshots[id] = SessionSnapshot(
            session = summary,
            messages = emptyList(),
            cursor = 0L,
            hasMore = false,
            activity = "idle",
            model = summary.model,
        )
        currentSessionId = id
        _acceptedCreate.value = CreateAcceptance(requestId, id)
        publish()
    }

    override suspend fun updateDraft(text: String) {
        val id = currentSessionId ?: return
        drafts[id] = text
        publish()
    }

    override suspend fun sendMessage(text: String) = sendMessage(text, null, emptyList())

    override suspend fun sendMessage(text: String, delivery: String?, uploadIds: List<String>) {
        val id = currentSessionId ?: return
        val snap = snapshots[id] ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        drafts[id] = ""
        val ts = System.currentTimeMillis()
        if (snap.activity == "running" && delivery != "steer") {
            val queued = QueueItem("dq-${UUID.randomUUID().toString().take(6)}", clean, "queue")
            snapshots[id] = snap.copy(pendingQueue = snap.pendingQueue + queued)
            publish()
            return
        }
        val userMsg = ChatMessage("u-${UUID.randomUUID().toString().take(8)}", "user", clean, ts, delivery = delivery)
        val updatedTitle = if (snap.messages.isEmpty()) clean.take(64) else snap.session.title
        val runningSession = snap.session.copy(title = updatedTitle, updatedAt = ts, running = true, waitingForAnswer = false)
        snapshots[id] = snap.copy(
            session = runningSession,
            messages = snap.messages + userMsg,
            cursor = snap.cursor + 1,
            activity = "running",
            activityDetail = ActivityDetail(turnStartedAt = ts, tool = "analyze"),
        )
        publish()
        scope.launch {
            delay(1_100L)
            val current = snapshots[id] ?: return@launch
            if (current.activity != "running") return@launch
            val replyTs = System.currentTimeMillis()
            val reply = ChatMessage(
                id = "a-${UUID.randomUUID().toString().take(8)}",
                role = "assistant",
                text = context.getString(R.string.mobile_demo_reply_done),
                createdAt = replyTs,
            )
            snapshots[id] = current.copy(
                session = current.session.copy(updatedAt = replyTs, running = false),
                messages = current.messages + reply,
                cursor = current.cursor + 1,
                activity = "idle",
                activityDetail = null,
                statistics = current.statistics ?: demoStatistics(1, 3, 18_400),
            )
            publish()
        }
    }

    override suspend fun queueAction(itemId: String, action: String) {
        val id = currentSessionId ?: return
        val snap = snapshots[id] ?: return
        val item = snap.pendingQueue.find { it.id == itemId } ?: return
        val remaining = snap.pendingQueue.filterNot { it.id == itemId }
        if (action == "steer") {
            val steered = ChatMessage("u-${UUID.randomUUID().toString().take(6)}", "user", item.text, System.currentTimeMillis(), delivery = "steer")
            snapshots[id] = snap.copy(pendingQueue = remaining, messages = snap.messages + steered)
        } else {
            snapshots[id] = snap.copy(pendingQueue = remaining)
        }
        publish()
    }

    override suspend fun rename(title: String) {
        val id = currentSessionId ?: return
        val snap = snapshots[id] ?: return
        snapshots[id] = snap.copy(session = snap.session.copy(title = title.trim()))
        publish()
    }

    override suspend fun selectModel(selection: ModelSelection) {
        val id = currentSessionId ?: return
        val snap = snapshots[id] ?: return
        val next = sessionModel(selection)
        snapshots[id] = snap.copy(session = snap.session.copy(model = next), model = next)
        publish()
    }

    override suspend fun answer(callId: String, answer: QuestionAnswer) {
        val id = currentSessionId ?: return
        val snap = snapshots[id] ?: return
        val chosen = answer.answers.flatMap { it.selected + listOfNotNull(it.custom) }.joinToString(", ")
        val resolved = ResolvedQuestion(callId, "answered", answer.answers)
        val ts = System.currentTimeMillis()
        val followUp = ChatMessage(
            id = "a-${UUID.randomUUID().toString().take(6)}",
            role = "assistant",
            text = if (russian) "Принял выбор (**$chosen**). Обновляю импорты и удаляю лишнюю зависимость." else "Got it (**$chosen**). Updating imports and removing the unused dependency.",
            createdAt = ts,
        )
        snapshots[id] = snap.copy(
            session = snap.session.copy(updatedAt = ts, waitingForAnswer = false, running = false),
            messages = snap.messages + followUp,
            pendingQuestions = snap.pendingQuestions.filterNot { it.callId == callId },
            resolvedQuestions = snap.resolvedQuestions.orEmpty() + resolved,
            activity = "idle",
        )
        publish()
    }

    override suspend fun skipQuestion(callId: String) {
        val id = currentSessionId ?: return
        val snap = snapshots[id] ?: return
        val resolved = ResolvedQuestion(callId, "skipped", emptyList())
        snapshots[id] = snap.copy(
            session = snap.session.copy(waitingForAnswer = false, running = false),
            pendingQuestions = snap.pendingQuestions.filterNot { it.callId == callId },
            resolvedQuestions = snap.resolvedQuestions.orEmpty() + resolved,
            activity = "idle",
        )
        publish()
    }

    override suspend fun models(): ModelCatalog = demoCatalog

    override suspend fun cancelRun() {
        val id = currentSessionId ?: return
        val snap = snapshots[id] ?: return
        snapshots[id] = snap.copy(
            session = snap.session.copy(running = false, runningSubagents = 0),
            activity = "idle",
            activityDetail = null,
            runningSubagents = 0,
        )
        publish()
    }

    override suspend fun resolvePending() = Unit
    override suspend fun abandonPending() = Unit
    override suspend fun forget() = onExit()
    override suspend fun setForeground(active: Boolean) = Unit
    override fun close() = Unit
}
