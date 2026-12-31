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
import com.example.core.NaturalCloudVoicePlayer
import com.example.core.NetworkMonitor
import com.example.core.NotificationStore
import com.example.core.OfflineAssistantEngine
import com.example.core.OfflineCommandEngine
import com.example.core.OnlineAiBrainService
import com.example.core.PendingSensitiveAction
import com.example.core.SettingsShortcut
import com.example.core.UrduVoiceStatus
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
import kotlinx.coroutines.Job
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

data class FailedAiQuery(
    val prompt: String,
    val lang: DetectedLang,
    val codingFocus: Boolean = false,
    val forceWebSearch: Boolean = false
)

class BabyAiViewModel(application: Application) : AndroidViewModel(application) {

    private val database = BabyAiDatabase.getInstance(application)
    private val settingsStore = SettingsStore(application)
    private val repository = BabyAiRepository(database.dao(), settingsStore)
    val deviceActions = DeviceActionsHelper(application)
    private val commandEngine = OfflineCommandEngine(deviceActions)
    private val networkMonitor = NetworkMonitor(application)
    private val onlineAiBrain = OnlineAiBrainService()
    private val naturalVoicePlayer = NaturalCloudVoicePlayer()

    private var cloudTtsJob: Job? = null
    private var continuousListenJob: Job? = null
    private var consecutiveSilentTurns = 0
    private var appInForeground = true
    private var micPermissionGranted = false

    val voiceEngine = VoiceEngine(
        context = application,
        onTranscriptReady = { transcript, _ ->
            consecutiveSilentTurns = 0
            submitUserInput(transcript)
        },
        onVoiceError = { err ->
            emitMessage(err)
        },
        onTtsCompleted = {
            scheduleContinuousListenIfEnabled(delayMs = 500L)
        },
        onSttSilence = {
            handleContinuousSilence()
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
    val urduVoiceStatus: StateFlow<UrduVoiceStatus> = voiceEngine.urduVoiceStatus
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

    private val _lastFailedQuery = MutableStateFlow<FailedAiQuery?>(null)
    val lastFailedQuery: StateFlow<FailedAiQuery?> = _lastFailedQuery.asStateFlow()

    private val _isUsingCloudVoice = MutableStateFlow(false)
    val isUsingCloudVoice: StateFlow<Boolean> = _isUsingCloudVoice.asStateFlow()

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
            // Seed a warm first-launch Urdu welcome message only when the database has zero messages.
            if (repository.countMessages() == 0) {
                val name = settings.value.userName
                repository.addMessage(
                    role = "assistant",
                    text = "السلام علیکم $name! میں بے بی اے آئی (ورژن 2.1) ہوں — مجھے Rehman Khosa نے بنایا ہے۔ مجھ سے قدرتی پاکستانی اردو، رومن اردو یا انگلش میں بول کر یا لکھ کر بات کریں۔ انٹرنیٹ آن ہونے پر آن لائن AI، لائیو انٹرنیٹ سرچ اور قدرتی فی میل اردو آواز کام کرتی ہے، اور آف لائن میں الارم، نوٹس، ٹاسکس، کیلکولیٹر اور ڈیوائس کمانڈز فوراً دستیاب ہیں۔",
                    source = "offline_cmd",
                    languageTag = "ur"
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

    fun setAppInForeground(inForeground: Boolean) {
        appInForeground = inForeground
        if (!inForeground) {
            stopAllSpeech()
        }
    }

    fun setMicPermissionGranted(granted: Boolean) {
        micPermissionGranted = granted
    }

    fun toggleMic(hasMicPermission: Boolean) {
        micPermissionGranted = hasMicPermission
        continuousListenJob?.cancel()
        continuousListenJob = null
        consecutiveSilentTurns = 0
        val state = voiceState.value
        if (_isUsingCloudVoice.value ||
            state == VoiceState.LISTENING ||
            state == VoiceState.SPEAKING ||
            state == VoiceState.WAKE_LISTENING
        ) {
            stopAllSpeech()
            return
        }
        if (!hasMicPermission) {
            _events.tryEmit(UiEvent.RequestMicPermission)
            return
        }
        val preferOffline = settings.value.offlineOnlyMode || !networkMonitor.checkCurrentConnectivity()
        voiceEngine.startListening(settings.value.languageMode, wakeMode = false, preferOffline = preferOffline)
    }

    fun stopAllSpeech() {
        continuousListenJob?.cancel()
        continuousListenJob = null
        cloudTtsJob?.cancel()
        cloudTtsJob = null
        naturalVoicePlayer.stop()
        _isUsingCloudVoice.value = false
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
    }

    private fun handleContinuousSilence() {
        val current = settings.value
        if (!current.continuousVoiceMode || !appInForeground || !micPermissionGranted) return
        consecutiveSilentTurns += 1
        if (consecutiveSilentTurns < 3) {
            scheduleContinuousListenIfEnabled(delayMs = 700L)
        } else {
            consecutiveSilentTurns = 0
            emitMessage(
                if (current.languageMode == LanguageMode.ENGLISH) {
                    "Continuous voice paused after 3 silent turns. Tap mic to resume."
                } else {
                    "مسلسل گفتگو خاموشی کی وجہ سے روک دی گئی ہے۔ دوبارہ شروع کرنے کے لیے مائیک دبائیں۔"
                }
            )
        }
    }

    private fun scheduleContinuousListenIfEnabled(delayMs: Long) {
        val current = settings.value
        if (!current.continuousVoiceMode || !appInForeground || !micPermissionGranted) return
        if (current.isMuted || _isAiLoading.value || _isUsingCloudVoice.value) return
        if (consecutiveSilentTurns >= 3) return
        continuousListenJob?.cancel()
        continuousListenJob = viewModelScope.launch {
            delay(delayMs)
            val s = settings.value
            if (s.continuousVoiceMode && appInForeground && micPermissionGranted &&
                !_isAiLoading.value && !_isUsingCloudVoice.value &&
                voiceState.value == VoiceState.IDLE
            ) {
                val preferOffline = s.offlineOnlyMode || !networkMonitor.checkCurrentConnectivity()
                voiceEngine.startListening(s.languageMode, wakeMode = false, preferOffline = preferOffline)
            }
        }
    }

    private fun speakReply(
        text: String,
        languageTag: String,
        forceSpeak: Boolean = false,
        preferOffline: Boolean = settings.value.offlineOnlyMode
    ) {
        val current = settings.value
        if (!forceSpeak && (current.isMuted || !current.autoSpeakReplies)) {
            if (!current.isMuted && !forceSpeak) {
                scheduleContinuousListenIfEnabled(delayMs = 600L)
            }
            return
        }

        cloudTtsJob?.cancel()
        naturalVoicePlayer.stop()
        voiceEngine.stopSpeaking()

        val canUseCloudVoice = current.useNaturalCloudVoice &&
            !current.offlineOnlyMode &&
            !preferOffline &&
            networkMonitor.checkCurrentConnectivity()

        if (canUseCloudVoice) {
            _isUsingCloudVoice.value = true
            cloudTtsJob = viewModelScope.launch {
                val result = naturalVoicePlayer.speakWithGeminiTts(
                    rawText = text,
                    languageTag = languageTag,
                    volume = current.ttsVolume,
                    onPlaybackStarted = {
                        voiceEngine.setExternalSpeakingState(true)
                    },
                    onPlaybackFinished = {
                        _isUsingCloudVoice.value = false
                        voiceEngine.setExternalSpeakingState(false)
                        scheduleContinuousListenIfEnabled(delayMs = 450L)
                    }
                )
                if (result.isFailure) {
                    _isUsingCloudVoice.value = false
                    voiceEngine.setExternalSpeakingState(false)
                    voiceEngine.speak(text, languageTag, forceSpeak = true, preferOffline = false)
                } else {
                    _isUsingCloudVoice.value = false
                }
            }
        } else {
            _isUsingCloudVoice.value = false
            voiceEngine.speak(text, languageTag, forceSpeak = forceSpeak, preferOffline = preferOffline)
        }
    }

    fun startWakeListeningIfEnabled(hasMicPermission: Boolean) {
        micPermissionGranted = hasMicPermission
        if (!hasMicPermission || !settings.value.wakeWordEnabled || settings.value.continuousVoiceMode) return
        if (voiceState.value == VoiceState.IDLE && !_isAiLoading.value && !_isUsingCloudVoice.value) {
            val preferOffline = settings.value.offlineOnlyMode || !networkMonitor.checkCurrentConnectivity()
            voiceEngine.startListening(settings.value.languageMode, wakeMode = true, preferOffline = preferOffline)
        }
    }

    fun retryLastFailedQuery() {
        val failed = _lastFailedQuery.value ?: return
        if (_isAiLoading.value) return
        _aiError.value = null
        _lastFailedQuery.value = null
        viewModelScope.launch {
            handleAiBrainQuery(
                prompt = failed.prompt,
                lang = failed.lang,
                codingFocus = failed.codingFocus,
                forceWebSearch = failed.forceWebSearch
            )
        }
    }

    fun dismissAiError() {
        _aiError.value = null
        _lastFailedQuery.value = null
    }

    fun submitUserInput(rawText: String, switchToChat: Boolean = false) {
        val input = rawText.trim()
        if (input.isBlank()) return
        if (switchToChat) _activeTab.value = BabyAiTab.CHAT
        _aiError.value = null
        _lastFailedQuery.value = null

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
                    outcome.switchLanguageMode?.let { mode ->
                        settingsStore.updateLanguageMode(mode)
                    }
                    if (outcome.openBuiltInCalculator) {
                        _activeTab.value = BabyAiTab.BRAIN
                    }
                    outcome.webSearchBrowserQuery?.let { query ->
                        deviceActions.openWebSearch(query).onFailure {
                            emitMessage("Could not open browser for web search.")
                        }
                    }
                    if (outcome.triggerFileSearch) {
                        _events.tryEmit(UiEvent.RequestFilePicker)
                    }
                    var finalReply = outcome.reply
                    if (outcome.openNotificationAccess) {
                        val granted = NotificationStore.isAccessGranted(getApplication())
                        _notificationAccessGranted.value = granted
                        finalReply = if (!granted) {
                            when (outcome.language) {
                                DetectedLang.URDU -> "نوٹیفیکیشن ایکسس ابھی آن نہیں ہے۔ Tasks ٹیب سے Notification Access آن کریں۔"
                                DetectedLang.ROMAN_URDU -> "Notification Access abhi on nahi hai, ${currentSettings.userName}. Tasks → Device Actions se on karein."
                                DetectedLang.ENGLISH -> "Notification Access is not enabled yet, ${currentSettings.userName}. Open Tasks → Device Actions → Notification Access to allow Baby AI to read recent notifications locally."
                            }
                        } else {
                            val list = capturedNotifications.value
                            if (list.isEmpty()) {
                                when (outcome.language) {
                                    DetectedLang.URDU -> "نوٹیفیکیشن ایکسس آن ہے، مگر ابھی کوئی نیا نوٹیفیکیشن موصول نہیں ہوا۔"
                                    DetectedLang.ROMAN_URDU -> "Notification Access active hai, lekin abhi koi naya notification nahi aaya."
                                    DetectedLang.ENGLISH -> "Notification Access is active, but no new notifications have arrived yet while Baby AI was running."
                                }
                            } else {
                                val header = when (outcome.language) {
                                    DetectedLang.URDU -> "تازہ نوٹیفیکیشنز:\n"
                                    DetectedLang.ROMAN_URDU -> "Taza local notifications:\n"
                                    DetectedLang.ENGLISH -> "Latest local notifications:\n"
                                }
                                header + list.take(5).joinToString("\n") {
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
                    speakReply(finalReply, outcome.language.tag)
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
                    speakReply(outcome.previewReply, outcome.language.tag)
                }

                is CommandOutcome.PassToAiBrain -> {
                    handleAiBrainQuery(
                        prompt = outcome.effectivePrompt.ifBlank { input },
                        lang = outcome.language,
                        codingFocus = outcome.codingFocus,
                        forceWebSearch = outcome.forceWebSearch
                    )
                }
            }
        }
    }

    private suspend fun handleAiBrainQuery(
        prompt: String,
        lang: DetectedLang,
        codingFocus: Boolean = false,
        forceWebSearch: Boolean = false
    ) {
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
            speakReply(reply, lang.tag, preferOffline = true)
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
            val recentDbMessages = repository.getRecentMessagesOnce(limit = 18)
            val result = onlineAiBrain.streamReply(
                prompt = prompt,
                userName = currentSettings.userName,
                languageMode = currentSettings.languageMode,
                detectedLang = lang,
                memories = activeMemories,
                recentHistory = recentDbMessages,
                codingFocus = codingFocus,
                forceWebSearch = forceWebSearch,
                onDelta = { partial ->
                    _streamingReply.value = partial
                }
            )
            val fullText = result.text
            _streamingReply.value = null
            _isAiLoading.value = false
            if (fullText.isNotBlank()) {
                _aiError.value = null
                _lastFailedQuery.value = null
                val replyLangTag = when {
                    fullText.any { it in '\u0600'..'\u06FF' } -> "ur"
                    else -> lang.tag
                }
                repository.addMessage(
                    role = "assistant",
                    text = fullText,
                    source = "online_ai",
                    languageTag = replyLangTag
                )
                voiceEngine.setIdle()
                speakReply(fullText, replyLangTag, preferOffline = false)
            } else {
                val msg = when (lang) {
                    DetectedLang.URDU -> "آن لائن اے آئی نے خالی جواب بھیجا۔ ذرا دوبارہ کوشش کریں۔"
                    DetectedLang.ROMAN_URDU -> "Online AI ne khali jawab bheja. Zara dobara koshish karein."
                    DetectedLang.ENGLISH -> "Baby AI received an empty reply from the online AI model. Please tap Retry."
                }
                _aiError.value = msg
                _lastFailedQuery.value = FailedAiQuery(prompt, lang, codingFocus, forceWebSearch)
                voiceEngine.setIdle()
                emitMessage(msg)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Online AI timed out", e)
            _streamingReply.value = null
            _isAiLoading.value = false
            val msg = onlineAiBrain.formatFriendlyError(e, lang)
            _aiError.value = msg
            _lastFailedQuery.value = FailedAiQuery(prompt, lang, codingFocus, forceWebSearch)
            repository.addMessage(role = "assistant", text = msg, source = "system_info", languageTag = lang.tag)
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
            val msg = onlineAiBrain.formatFriendlyError(e, lang)
            _aiError.value = msg
            _lastFailedQuery.value = FailedAiQuery(prompt, lang, codingFocus, forceWebSearch)
            repository.addMessage(role = "assistant", text = msg, source = "system_info", languageTag = lang.tag)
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
    fun speakMessage(text: String, languageTag: String = "ur") {
        speakReply(text, languageTag, forceSpeak = true)
    }

    fun testSelectedVoice() {
        val name = settings.value.userName
        val mode = settings.value.languageMode
        val sample = when (mode) {
            LanguageMode.URDU, LanguageMode.AUTO ->
                "السلام علیکم $name! میں بے بی اے آئی ہوں۔ مجھے Rehman Khosa نے بنایا ہے۔ کیا میری قدرتی اردو آواز صاف سنائی دے رہی ہے؟"
            LanguageMode.ROMAN_URDU ->
                "Assalam-o-Alaikum $name, main Baby AI hoon. Mujhe Rehman Khosa ne banaya hai. Kya aap mujhe saaf sun pa rahe hain?"
            LanguageMode.ENGLISH ->
                "Hello $name! I am Baby AI, your personal smart assistant created by Rehman Khosa. Ready whenever you are."
        }
        val tag = when (mode) {
            LanguageMode.ENGLISH -> "en"
            LanguageMode.ROMAN_URDU -> "ru"
            else -> "ur"
        }
        speakReply(sample, tag, forceSpeak = true)
    }

    fun openWebSearch(query: String) {
        deviceActions.openWebSearch(query).onFailure {
            emitMessage("Could not open browser for search.")
        }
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
        if (next) stopAllSpeech()
    }
    fun setAutoSpeak(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoSpeak(enabled) }
    fun setUseNaturalCloudVoice(enabled: Boolean) = viewModelScope.launch { settingsStore.setUseNaturalCloudVoice(enabled) }
    fun setContinuousVoiceMode(enabled: Boolean) = viewModelScope.launch {
        consecutiveSilentTurns = 0
        settingsStore.setContinuousVoiceMode(enabled)
        if (!enabled) {
            continuousListenJob?.cancel()
            continuousListenJob = null
        } else {
            emitMessage(
                if (settings.value.languageMode == LanguageMode.ENGLISH) {
                    "Continuous voice enabled while app is open."
                } else {
                    "مسلسل اردو گفتگو آن ہو گئی ہے۔ ایپ کھلی رہنے پر میں خود سنتی رہوں گی۔"
                }
            )
        }
    }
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
        continuousListenJob?.cancel()
        cloudTtsJob?.cancel()
        naturalVoicePlayer.stop()
        voiceEngine.release()
        networkMonitor.unregister()
    }
}
