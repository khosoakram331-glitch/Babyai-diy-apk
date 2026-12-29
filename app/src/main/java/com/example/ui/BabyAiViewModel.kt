package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CapturedNotification
import com.example.core.CommandOutcome
import com.example.core.DetectedLang
import com.example.core.DeviceActionsHelper
import com.example.core.InstalledAppInfo
import com.example.core.MathEvaluator
import com.example.core.NetworkMonitor
import com.example.core.NotificationStore
import com.example.core.OfflineAssistantEngine
import com.example.core.OfflineCommandEngine
import com.example.core.OnlineAiBrainService
import com.example.core.PendingSensitiveAction
import com.example.core.SettingsShortcut
import com.example.core.VoiceEngine
import com.example.core.VoiceOption
import com.example.core.VoiceState
import com.example.data.local.BabyAiDatabase
import com.example.data.local.BabyAiRepository
import com.example.data.local.BabyAiSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.LanguageMode
import com.example.data.local.MemoryFactEntity
import com.example.data.local.NoteEntity
import com.example.data.local.SettingsStore
import com.example.data.local.TaskReminderEntity
import com.example.data.local.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "BabyAiViewModel"

enum class BabyAiTab {
    VOICE, CHAT, BRAIN, TASKS, SETTINGS
}

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data object RequestFilePicker : UiEvent
    data object RequestModelPicker : UiEvent
    data object RequestMicPermission : UiEvent
}

data class PickedFileInfo(
    val name: String,
    val sizeLabel: String,
    val mimeType: String,
    val uriString: String
)

class BabyAiViewModel(application: Application) : AndroidViewModel(application) {

    private val database = BabyAiDatabase.getInstance(application)
    private val settingsStore = SettingsStore(application)
    private val repository = BabyAiRepository(database.dao(), settingsStore)
    val deviceActions = DeviceActionsHelper(application)
    private val commandEngine = OfflineCommandEngine(deviceActions)
    private val networkMonitor = NetworkMonitor(application)
    private val onlineAiBrain = OnlineAiBrainService()

    val voiceEngine = VoiceEngine(
        context = application,
        onTranscriptReady = { transcript, _ ->
            submitUserInput(transcript)
        },
        onVoiceError = { err ->
            emitMessage(err)
        }
    )

    val settings: StateFlow<BabyAiSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, BabyAiSettings())

    val messages: StateFlow<List<ChatMessageEntity>> = repository.messages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NoteEntity>> = repository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tasks: StateFlow<List<TaskReminderEntity>> = repository.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryFactEntity>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val voiceState: StateFlow<VoiceState> = voiceEngine.voiceState
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val audioLevel: StateFlow<Float> = voiceEngine.audioLevel
    val availableVoices: StateFlow<List<VoiceOption>> = voiceEngine.availableVoices
    val ttsReady: StateFlow<Boolean> = voiceEngine.ttsReady
    val sttAvailable: StateFlow<Boolean> = voiceEngine.sttAvailable
    val capturedNotifications: StateFlow<List<CapturedNotification>> = NotificationStore.notifications

    private val _activeTab = MutableStateFlow(BabyAiTab.VOICE)
    val activeTab: StateFlow<BabyAiTab> = _activeTab.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _isAiLoading = MutableStateFlow(false)
    val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingSensitiveAction?>(null)
    val pendingConfirmation: StateFlow<PendingSensitiveAction?> = _pendingConfirmation.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _lastPickedFile = MutableStateFlow<PickedFileInfo?>(null)
    val lastPickedFile: StateFlow<PickedFileInfo?> = _lastPickedFile.asStateFlow()

    private val _flashlightOn = MutableStateFlow(false)
    val flashlightOn: StateFlow<Boolean> = _flashlightOn.asStateFlow()

    private val _calcOutput = MutableStateFlow("")
    val calcOutput: StateFlow<String> = _calcOutput.asStateFlow()

    private val _notificationAccessGranted = MutableStateFlow(
        NotificationStore.isAccessGranted(application)
    )
    val notificationAccessGranted: StateFlow<Boolean> = _notificationAccessGranted.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            settings.collect { s ->
                voiceEngine.applyVoiceSettings(s)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _installedApps.value = deviceActions.getLaunchableApps()
        }
        viewModelScope.launch {
            // Seed a warm first-launch welcome message only when the database has zero messages.
            if (repository.countMessages() == 0) {
                val name = settings.value.userName
                repository.addMessage(
                    role = "assistant",
                    text = "Assalam-o-Alaikum $name! Main Baby AI hoon — ab 100% Offline-First mode mein! Voice commands, notes, reminders, alarms, calculator, unit converter, YouTube/editing/prompt/script/code templates, Android fixes, memory, apps aur settings sab bina internet ke kaam karte hain.",
                    source = "offline_brain",
                    languageTag = "ru"
                )
            }
        }
    }

    fun selectTab(tab: BabyAiTab) {
        _activeTab.value = tab
    }

    fun refreshDeviceState() {
        _notificationAccessGranted.value = NotificationStore.isAccessGranted(getApplication())
        voiceEngine.refreshVoices()
        viewModelScope.launch(Dispatchers.IO) {
            _installedApps.value = deviceActions.getLaunchableApps()
        }
    }

    fun toggleMic(hasMicPermission: Boolean) {
        val state = voiceState.value
        if (state == VoiceState.LISTENING || state == VoiceState.SPEAKING || state == VoiceState.WAKE_LISTENING) {
            voiceEngine.stopListening()
            voiceEngine.stopSpeaking()
            return
        }
        if (!hasMicPermission) {
            _events.tryEmit(UiEvent.RequestMicPermission)
            return
        }
        voiceEngine.startListening(settings.value.languageMode, wakeMode = false)
    }

    fun startWakeListeningIfEnabled(hasMicPermission: Boolean) {
        if (!hasMicPermission || !settings.value.wakeWordEnabled) return
        if (voiceState.value == VoiceState.IDLE && !_isAiLoading.value) {
            voiceEngine.startListening(settings.value.languageMode, wakeMode = true)
        }
    }

    fun submitUserInput(rawText: String, switchToChat: Boolean = false) {
        val input = rawText.trim()
        if (input.isBlank()) return
        if (switchToChat) _activeTab.value = BabyAiTab.CHAT
        _aiError.value = null

        viewModelScope.launch {
            val currentSettings = settings.value
            val lang = commandEngine.detectLanguage(input, currentSettings.languageMode)
            repository.addMessage(role = "user", text = input, source = "user", languageTag = lang.tag)

            val outcome = commandEngine.process(
                rawInput = input,
                userName = currentSettings.userName,
                languageMode = currentSettings.languageMode,
                confirmSensitive = currentSettings.confirmSensitiveActions,
                memoryEnabled = currentSettings.memoryEnabled,
                existingMemories = memories.value,
                existingNotes = notes.value,
                existingTasks = tasks.value
            )

            when (outcome) {
                is CommandOutcome.Handled -> {
                    outcome.saveNote?.let { (title, content) ->
                        repository.addNote(title = title, content = content, category = "Voice")
                    }
                    outcome.saveTask?.let { (title, isReminder) ->
                        repository.addTask(title = title, isReminder = isReminder)
                    }
                    outcome.saveMemory?.let { (key, value) ->
                        repository.rememberFact(key, value)
                    }
                    outcome.adjustVolumeDirection?.let { dir ->
                        val volMsg = deviceActions.adjustMediaVolume(dir)
                        emitMessage(volMsg)
                    }
                    if (outcome.triggerFileSearch) {
                        _events.tryEmit(UiEvent.RequestFilePicker)
                    }
                    var finalReply = outcome.reply
                    if (outcome.openNotificationAccess) {
                        val granted = NotificationStore.isAccessGranted(getApplication())
                        _notificationAccessGranted.value = granted
                        finalReply = if (!granted) {
                            "Notification Access is not enabled yet, ${currentSettings.userName}. Open Tasks → Device Actions → Notification Access to allow Baby AI to read recent notifications locally."
                        } else {
                            val list = capturedNotifications.value
                            if (list.isEmpty()) {
                                "Notification Access is active, but no new notifications have arrived yet while Baby AI was running."
                            } else {
                                "Latest local notifications:\n" + list.take(5).joinToString("\n") {
                                    "• ${it.appName}: ${it.title} — ${it.text}"
                                }
                            }
                        }
                    }
                    repository.addMessage(
                        role = "assistant",
                        text = finalReply,
                        source = outcome.source,
                        languageTag = outcome.language.tag
                    )
                    voiceEngine.setIdle()
                    voiceEngine.speak(finalReply, outcome.language.tag)
                }

                is CommandOutcome.ConfirmRequired -> {
                    repository.addMessage(
                        role = "assistant",
                        text = outcome.previewReply,
                        source = "offline_cmd",
                        languageTag = outcome.language.tag
                    )
                    _pendingConfirmation.value = outcome.action
                    voiceEngine.setIdle()
                    voiceEngine.speak(outcome.previewReply, outcome.language.tag)
                }

                is CommandOutcome.PassToAiBrain -> {
                    handleAiBrainQuery(input, outcome.language)
                }
            }
        }
    }

    private suspend fun handleAiBrainQuery(prompt: String, lang: DetectedLang) {
        val currentSettings = settings.value
        val online = networkMonitor.checkCurrentConnectivity()

        if (currentSettings.offlineOnlyMode || !online) {
            val reply = OfflineAssistantEngine.answerOffline(
                prompt = prompt,
                userName = currentSettings.userName,
                lang = lang,
                memories = memories.value,
                notes = notes.value,
                tasks = tasks.value
            )
            repository.addMessage(
                role = "assistant",
                text = reply,
                source = "offline_brain",
                languageTag = lang.tag
            )
            voiceEngine.setIdle()
            voiceEngine.speak(reply, lang.tag)
            return
        }

        _isAiLoading.value = true
        _streamingReply.value = ""
        try {
            val activeMemories = if (currentSettings.memoryEnabled) {
                repository.getAllMemoriesOnce()
            } else {
                emptyList()
            }
            val fullText = onlineAiBrain.streamReply(
                prompt = prompt,
                userName = currentSettings.userName,
                languageMode = currentSettings.languageMode,
                memories = activeMemories,
                recentHistory = messages.value,
                onDelta = { partial ->
                    _streamingReply.value = partial
                }
            )
            _streamingReply.value = null
            _isAiLoading.value = false
            if (fullText.isNotBlank()) {
                repository.addMessage(
                    role = "assistant",
                    text = fullText,
                    source = "online_ai",
                    languageTag = lang.tag
                )
                voiceEngine.setIdle()
                voiceEngine.speak(fullText, lang.tag)
            } else {
                val msg = "Baby AI received an empty reply from the online AI model. Please try again."
                _aiError.value = msg
                voiceEngine.setIdle()
                emitMessage(msg)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Online AI timed out", e)
            _streamingReply.value = null
            _isAiLoading.value = false
            val msg = "The online AI request timed out. Check your connection or try a shorter prompt."
            _aiError.value = msg
            repository.addMessage(role = "assistant", text = msg, source = "system_info", languageTag = "en")
            voiceEngine.setIdle()
        } catch (e: CancellationException) {
            _streamingReply.value = null
            _isAiLoading.value = false
            voiceEngine.setIdle()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Online AI failed", e)
            _streamingReply.value = null
            _isAiLoading.value = false
            val msg = "Online AI error: ${e.localizedMessage ?: "Unable to reach AI Brain."}"
            _aiError.value = msg
            repository.addMessage(role = "assistant", text = msg, source = "system_info", languageTag = "en")
            voiceEngine.setIdle()
        }
    }

    fun confirmPendingAction() {
        val action = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null

        viewModelScope.launch {
            val message = when (action) {
                is PendingSensitiveAction.SetAlarm -> {
                    deviceActions.setAlarm(action.hour, action.minute, action.label).fold(
                        onSuccess = { "Opening Clock app to confirm your alarm." },
                        onFailure = { "Could not open Clock app: ${it.localizedMessage}" }
                    )
                }
                is PendingSensitiveAction.SetTimer -> {
                    deviceActions.setTimer(action.seconds, action.label).fold(
                        onSuccess = { "Opening Clock app to start your timer." },
                        onFailure = { "Could not start timer: ${it.localizedMessage}" }
                    )
                }
                is PendingSensitiveAction.LaunchApp -> {
                    deviceActions.launchApp(action.app.packageName).fold(
                        onSuccess = { "Opened ${action.app.label}." },
                        onFailure = { "Couldn't open ${action.app.label}: ${it.localizedMessage}" }
                    )
                }
                is PendingSensitiveAction.OpenSettings -> {
                    deviceActions.openSettings(action.shortcut).fold(
                        onSuccess = { "Opened $it settings." },
                        onFailure = { "Couldn't open settings: ${it.localizedMessage}" }
                    )
                }
                is PendingSensitiveAction.ToggleFlashlight -> {
                    deviceActions.toggleFlashlight(action.enable).fold(
                        onSuccess = { on ->
                            _flashlightOn.value = on
                            if (on) "Flashlight turned ON." else "Flashlight turned OFF."
                        },
                        onFailure = { "Flashlight unavailable: ${it.localizedMessage}" }
                    )
                }
                PendingSensitiveAction.ClearHistory -> {
                    repository.clearMessages()
                    "Chat history cleared."
                }
                PendingSensitiveAction.ClearMemory -> {
                    repository.clearMemories()
                    "Local memory cleared."
                }
            }
            emitMessage(message)
            repository.addMessage(role = "assistant", text = message, source = "offline_cmd", languageTag = "en")
        }
    }

    fun dismissPendingAction() {
        _pendingConfirmation.value = null
        emitMessage("Action cancelled.")
    }

    fun requestClearHistory() {
        _pendingConfirmation.value = PendingSensitiveAction.ClearHistory
    }

    fun requestClearMemory() {
        _pendingConfirmation.value = PendingSensitiveAction.ClearMemory
    }

    // Notes & Tasks CRUD
    fun addNote(title: String, content: String, category: String = "General") {
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch {
            repository.addNote(
                title = title.ifBlank { content.split(" ").take(4).joinToString(" ") },
                content = content.ifBlank { title },
                category = category
            )
            emitMessage("Note saved offline.")
        }
    }

    fun toggleNotePin(note: NoteEntity) {
        viewModelScope.launch { repository.toggleNotePin(note) }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { repository.deleteNote(id) }
    }

    fun addTask(title: String, dueLabel: String = "", isReminder: Boolean = false) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.addTask(title, dueLabel, isReminder)
            emitMessage(if (isReminder) "Reminder added." else "Task added.")
        }
    }

    fun toggleTask(task: TaskReminderEntity) {
        viewModelScope.launch { repository.toggleTaskComplete(task) }
    }

    fun deleteTask(id: Long) {
        viewModelScope.launch { repository.deleteTask(id) }
    }

    // Local Memory CRUD
    fun addMemory(key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        viewModelScope.launch {
            repository.rememberFact(key, value)
            emitMessage("Saved to Baby AI's local memory.")
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { repository.deleteMemory(id) }
    }

    // Offline Calculator
    fun evaluateCalculator(expr: String) {
        val result = MathEvaluator.evaluateStrict(expr)
        _calcOutput.value = result.fold(
            onSuccess = { "= ${it.formatted}" },
            onFailure = { "Error: ${it.localizedMessage ?: "invalid expression"}" }
        )
    }

    // Device actions direct
    fun launchApp(app: InstalledAppInfo) {
        if (settings.value.confirmSensitiveActions) {
            _pendingConfirmation.value = PendingSensitiveAction.LaunchApp(
                app = app,
                description = "Open ${app.label} on your device?"
            )
        } else {
            deviceActions.launchApp(app.packageName)
                .onFailure { emitMessage("Could not launch ${app.label}.") }
        }
    }

    fun openSettingsShortcut(shortcut: SettingsShortcut) {
        deviceActions.openSettings(shortcut)
            .onFailure { emitMessage("Unable to open ${shortcut.label} settings.") }
    }

    fun toggleFlashlightDirect() {
        deviceActions.toggleFlashlight().fold(
            onSuccess = { on ->
                _flashlightOn.value = on
                emitMessage(if (on) "Flashlight ON" else "Flashlight OFF")
            },
            onFailure = { emitMessage("Flashlight error: ${it.localizedMessage}") }
        )
    }

    fun clearNotifications() {
        NotificationStore.clear()
        emitMessage("Cleared cached notification preview.")
    }

    fun openFilePicker() {
        _events.tryEmit(UiEvent.RequestFilePicker)
    }

    fun openModelPicker() {
        _events.tryEmit(UiEvent.RequestModelPicker)
    }

    fun handlePickedFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val info = queryFileMeta(uri)
            _lastPickedFile.value = info
            withContext(Dispatchers.Main) {
                emitMessage("Selected file: ${info.name} (${info.sizeLabel})")
            }
        }
    }

    fun handlePickedLocalModel(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val info = queryFileMeta(uri)
            val rawSize = queryFileSizeBytes(uri)
            settingsStore.setLocalModel(info.name, uri.toString(), rawSize)
            withContext(Dispatchers.Main) {
                emitMessage("Local model tracked: ${info.name}")
            }
        }
    }

    fun clearLocalModel() {
        viewModelScope.launch {
            settingsStore.clearLocalModel()
            emitMessage("Removed tracked local model file.")
        }
    }

    private fun queryFileMeta(uri: Uri): PickedFileInfo {
        val resolver = getApplication<Application>().contentResolver
        var name = "Selected file"
        var size = -1L
        runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val mime = resolver.getType(uri) ?: "Unknown type"
        return PickedFileInfo(
            name = name,
            sizeLabel = formatBytes(size),
            mimeType = mime,
            uriString = uri.toString()
        )
    }

    private fun queryFileSizeBytes(uri: Uri): Long {
        val resolver = getApplication<Application>().contentResolver
        return runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) cursor.getLong(idx) else 0L
                } else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
            else -> String.format(java.util.Locale.US, "%.0f KB", kb)
        }
    }

    // Voice Replay & Settings Mutators
    fun speakMessage(text: String, languageTag: String = "en") {
        voiceEngine.speak(text, languageTag, forceSpeak = true)
    }

    fun testSelectedVoice() {
        val name = settings.value.userName
        val sample = when (settings.value.languageMode) {
            LanguageMode.URDU -> "السلام علیکم $name، میں بے بی اے آئی ہوں۔ میری آواز کیسی لگ رہی ہے؟"
            LanguageMode.ROMAN_URDU -> "Assalam-o-Alaikum $name, main Baby AI hoon. Kya aap mujhe saaf sun pa rahe hain?"
            else -> "Hello $name! I am Baby AI, your personal smart assistant. Ready whenever you are."
        }
        voiceEngine.speak(sample, if (settings.value.languageMode == LanguageMode.URDU) "ur" else "en", forceSpeak = true)
    }

    fun updateUserName(name: String) = viewModelScope.launch { settingsStore.updateUserName(name) }
    fun updateLanguageMode(mode: LanguageMode) = viewModelScope.launch { settingsStore.updateLanguageMode(mode) }
    fun updateThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsStore.updateThemeMode(mode) }
    fun updateSpeechRate(rate: Float) = viewModelScope.launch { settingsStore.updateSpeechRate(rate) }
    fun updateSpeechPitch(pitch: Float) = viewModelScope.launch { settingsStore.updateSpeechPitch(pitch) }
    fun updatePreferredVoice(name: String) = viewModelScope.launch { settingsStore.updatePreferredVoice(name) }
    fun updateTtsVolume(volume: Float) = viewModelScope.launch { settingsStore.updateTtsVolume(volume) }
    fun toggleMute() = viewModelScope.launch {
        val next = !settings.value.isMuted
        settingsStore.setMuted(next)
        if (next) voiceEngine.stopSpeaking()
    }
    fun setAutoSpeak(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoSpeak(enabled) }
    fun setWakeWordEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setWakeWordEnabled(enabled) }
    fun toggleOfflineOnlyMode() = viewModelScope.launch {
        val next = !settings.value.offlineOnlyMode
        settingsStore.setOfflineOnlyMode(next)
        emitMessage(if (next) "Offline-Only Mode enabled — zero network requests." else "Online AI Brain allowed when internet is available.")
    }
    fun setOfflineOnlyMode(enabled: Boolean) = viewModelScope.launch { settingsStore.setOfflineOnlyMode(enabled) }
    fun setMemoryEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setMemoryEnabled(enabled) }
    fun setConfirmSensitiveActions(enabled: Boolean) = viewModelScope.launch { settingsStore.setConfirmSensitiveActions(enabled) }

    fun openTtsDownloadSettings() {
        deviceActions.openTtsInstallData().onFailure {
            deviceActions.openSettings(SettingsShortcut.TTS)
        }
    }

    fun emitMessage(msg: String) {
        _events.tryEmit(UiEvent.ShowMessage(msg))
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
        networkMonitor.unregister()
    }
}
