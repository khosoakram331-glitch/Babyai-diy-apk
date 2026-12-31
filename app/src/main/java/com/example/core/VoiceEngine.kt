package com.example.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.local.BabyAiSettings
import com.example.data.local.LanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceEngine"
private const val END_OF_SPEECH_WATCHDOG_MS = 8_000L

enum class VoiceState {
    IDLE,
    WAKE_LISTENING,
    LISTENING,
    PROCESSING,
    SPEAKING
}

enum class UrduVoiceStatus(val label: String, val urduLabel: String) {
    CHECKING("Checking device Urdu voice...", "اردو آواز چیک ہو رہی ہے..."),
    OFFLINE_READY("Urdu offline voice ready", "آف لائن اردو آواز تیار ہے"),
    ONLINE_ONLY("Urdu voice available online (download offline pack for offline use)", "اردو آواز آن لائن دستیاب ہے (آف لائن استعمال کے لیے پیک ڈاؤن لوڈ کریں)"),
    HINDI_FALLBACK("No Urdu voice installed — using Hindi fallback (tap Download Urdu Voice)", "اردو آواز موجود نہیں — ہندی آواز استعمال ہو رہی ہے"),
    MISSING("Urdu voice not installed on this device", "اس فون میں اردو آواز موجود نہیں ہے")
}

data class VoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isOfflineReady: Boolean,
    val isLikelyFemale: Boolean
)

class VoiceEngine(
    private val context: Context,
    private val onTranscriptReady: (text: String, isWakeTriggered: Boolean) -> Unit,
    private val onVoiceError: (message: String) -> Unit,
    private val onTtsCompleted: () -> Unit = {},
    private val onSttSilence: () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsInitialized = false
    private var availableRawVoices: List<Voice> = emptyList()
    private var currentSettings: BabyAiSettings = BabyAiSettings()
    private var isWakeModeSession = false
    private var lastSttResultDelivered = false

    private val watchdogRunnable = Runnable {
        if (!lastSttResultDelivered && _voiceState.value == VoiceState.PROCESSING) {
            Log.w(TAG, "SpeechRecognizer watchdog fired after endOfSpeech without results.")
            destroyRecognizerImmediate()
            _audioLevel.value = 0f
            _partialTranscript.value = ""
            _voiceState.value = VoiceState.IDLE
            onVoiceError(
                if (prefersUrduErrors()) {
                    "آواز کا جواب وقت پر نہیں ملا۔ دوبارہ مائیک دبا کر بولیں۔"
                } else {
                    "Speech recognition timed out. Please tap the mic and try again."
                }
            )
        }
    }

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f) // Normalized 0f..1f
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _urduVoiceStatus = MutableStateFlow(UrduVoiceStatus.CHECKING)
    val urduVoiceStatus: StateFlow<UrduVoiceStatus> = _urduVoiceStatus.asStateFlow()

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private val _sttAvailable = MutableStateFlow(
        SpeechRecognizer.isRecognitionAvailable(appContext)
    )
    val sttAvailable: StateFlow<Boolean> = _sttAvailable.asStateFlow()

    private val femaleNameHints = listOf(
        "female", "woman", "sfg", "tpf", "tpd", "iol", "samantha", "karen", "victoria",
        "moira", "tessa", "aria", "jenny", "zira", "heera", "priya", "rhea", "sadia",
        "uzma", "aisha", "fema", "f0", "en-us-x-sfg", "en-us-x-tpf", "en-in-x-ahp",
        "en-in-x-ena", "ur-pk-x-cfn", "ur-pk-x-urm", "ur-in-x-urc", "hi-in-x-hia",
        "hi-in-x-hic", "hi-in-x-hie"
    )

    init {
        initTts()
    }

    private fun prefersUrduErrors(): Boolean =
        currentSettings.languageMode == LanguageMode.URDU || currentSettings.languageMode == LanguageMode.AUTO

    private fun initTts() {
        runCatching {
            textToSpeech = TextToSpeech(appContext) { status ->
                runOnMain {
                    if (status == TextToSpeech.SUCCESS) {
                        ttsInitialized = true
                        _ttsReady.value = true
                        setupTtsListener()
                        refreshVoices()
                        applyVoiceSettings(currentSettings)
                    } else {
                        Log.w(TAG, "TTS initialization returned status=$status")
                        _ttsReady.value = false
                        _urduVoiceStatus.value = UrduVoiceStatus.MISSING
                    }
                }
            }
        }.onFailure {
            Log.e(TAG, "Failed to initialize TextToSpeech", it)
            _ttsReady.value = false
            _urduVoiceStatus.value = UrduVoiceStatus.MISSING
        }
    }

    private fun setupTtsListener() {
        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                runOnMain { _voiceState.value = VoiceState.SPEAKING }
            }

            override fun onDone(utteranceId: String?) {
                runOnMain {
                    _audioLevel.value = 0f
                    if (_voiceState.value == VoiceState.SPEAKING) {
                        _voiceState.value = VoiceState.IDLE
                    }
                    onTtsCompleted()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                runOnMain {
                    _audioLevel.value = 0f
                    if (_voiceState.value == VoiceState.SPEAKING) {
                        _voiceState.value = VoiceState.IDLE
                    }
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                runOnMain {
                    Log.w(TAG, "TTS utterance error code=$errorCode")
                    _audioLevel.value = 0f
                    if (_voiceState.value == VoiceState.SPEAKING) {
                        _voiceState.value = VoiceState.IDLE
                    }
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                runOnMain {
                    _audioLevel.value = 0f
                    if (_voiceState.value == VoiceState.SPEAKING) {
                        _voiceState.value = VoiceState.IDLE
                    }
                }
            }
        })
    }

    fun refreshVoices() {
        val tts = textToSpeech ?: return
        if (!ttsInitialized) return
        val voices = runCatching { tts.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        availableRawVoices = voices

        val urduVoices = voices.filter { it.locale.language.equals("ur", ignoreCase = true) }
        val hindiVoices = voices.filter { it.locale.language.equals("hi", ignoreCase = true) }

        _urduVoiceStatus.value = when {
            urduVoices.any { !it.isNetworkConnectionRequired } -> UrduVoiceStatus.OFFLINE_READY
            urduVoices.isNotEmpty() -> UrduVoiceStatus.ONLINE_ONLY
            hindiVoices.isNotEmpty() -> UrduVoiceStatus.HINDI_FALLBACK
            else -> {
                val langCheck = runCatching {
                    tts.isLanguageAvailable(Locale.forLanguageTag("ur-PK"))
                }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (langCheck >= TextToSpeech.LANG_AVAILABLE) {
                    UrduVoiceStatus.OFFLINE_READY
                } else {
                    UrduVoiceStatus.MISSING
                }
            }
        }

        val mapped = voices
            .filter { voice ->
                val lang = voice.locale.language.lowercase(Locale.ROOT)
                lang == "ur" || lang == "en" || lang == "hi"
            }
            .sortedWith(
                compareByDescending<Voice> { it.locale.language.equals("ur", ignoreCase = true) }
                    .thenByDescending { isLikelyFemaleVoice(it) }
                    .thenByDescending { !it.isNetworkConnectionRequired }
                    .thenBy { it.locale.toLanguageTag() }
            )
            .take(50)
            .map { voice ->
                val offline = !voice.isNetworkConnectionRequired
                val female = isLikelyFemaleVoice(voice)
                val langName = voice.locale.getDisplayName(Locale.ENGLISH)
                val tags = buildList {
                    if (offline) add("Offline") else add("Online")
                    if (female) add("Female")
                }.joinToString(" • ")
                VoiceOption(
                    name = voice.name,
                    displayLabel = "$langName ($tags)",
                    localeTag = voice.locale.toLanguageTag(),
                    isOfflineReady = offline,
                    isLikelyFemale = female
                )
            }
        _availableVoices.value = mapped
    }

    private fun isLikelyFemaleVoice(voice: Voice): Boolean {
        val lowerName = voice.name.lowercase(Locale.ROOT)
        val features = voice.features?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
        if (lowerName.contains("male") && !lowerName.contains("female")) return false
        return femaleNameHints.any { lowerName.contains(it) || features.contains(it) }
    }

    fun applyVoiceSettings(settings: BabyAiSettings) {
        currentSettings = settings
        val tts = textToSpeech ?: return
        if (!ttsInitialized) return

        tts.setSpeechRate(settings.speechRate.coerceIn(0.6f, 1.6f))
        tts.setPitch(settings.speechPitch.coerceIn(0.8f, 1.4f))

        val preferred = settings.preferredVoiceName
        val selectedVoice = if (preferred.isNotBlank()) {
            availableRawVoices.firstOrNull { it.name == preferred }
        } else {
            pickBestFemaleVoice(
                preferredLangTag = if (settings.languageMode == LanguageMode.ENGLISH) "en" else "ur",
                preferOffline = settings.offlineOnlyMode
            )
        }
        if (selectedVoice != null) {
            runCatching { tts.voice = selectedVoice }
        }
    }

    private fun pickBestFemaleVoice(preferredLangTag: String?, preferOffline: Boolean): Voice? {
        val wantUrdu = preferredLangTag == "ur"
        val wantRoman = preferredLangTag == "ru"

        val candidates = availableRawVoices.filter { voice ->
            val lang = voice.locale.language.lowercase(Locale.ROOT)
            when {
                wantUrdu -> lang == "ur" || lang == "hi"
                wantRoman -> lang == "en" || lang == "hi"
                else -> lang == "en" || lang == "ur"
            }
        }
        if (candidates.isEmpty()) return null

        return candidates.sortedWith(
            compareByDescending<Voice> {
                if (wantUrdu) it.locale.language.equals("ur", ignoreCase = true) else it.locale.language.equals("en", ignoreCase = true)
            }
                .thenByDescending { isLikelyFemaleVoice(it) }
                .thenByDescending { if (preferOffline) !it.isNetworkConnectionRequired else true }
                .thenByDescending {
                    when {
                        wantUrdu -> it.locale.country.equals("PK", ignoreCase = true)
                        wantRoman -> it.locale.country.equals("IN", ignoreCase = true) || it.locale.country.equals("PK", ignoreCase = true)
                        else -> it.locale.country.equals("US", ignoreCase = true) || it.locale.country.equals("IN", ignoreCase = true)
                    }
                }
                .thenByDescending { !it.isNetworkConnectionRequired }
        ).firstOrNull()
    }

    fun speak(
        rawText: String,
        languageTag: String = "ur",
        forceSpeak: Boolean = false,
        preferOffline: Boolean = currentSettings.offlineOnlyMode
    ) = runOnMain {
        val tts = textToSpeech
        if (!forceSpeak && (currentSettings.isMuted || !currentSettings.autoSpeakReplies)) return@runOnMain
        if (!ttsInitialized || tts == null) {
            onVoiceError(
                if (prefersUrduErrors()) {
                    "آواز کا انجن (TTS) ابھی شروع ہو رہا ہے یا دستیاب نہیں ہے۔"
                } else {
                    "Text-to-Speech engine is still starting or unavailable on this device."
                }
            )
            return@runOnMain
        }

        // Detect actual script of the reply so Urdu replies ALWAYS use an Urdu voice
        val effectiveLang = when {
            rawText.any { it in '\u0600'..'\u06FF' } -> "ur"
            languageTag == "ur" -> "ur"
            languageTag == "ru" -> "ru"
            else -> "en"
        }

        // Clean markdown symbols and code blocks so spoken Urdu/English sounds natural
        val cleanText = rawText
            .replace(
                Regex("```[\\s\\S]*?```"),
                if (effectiveLang == "ur") " کوڈ اسکرین پر دکھایا گیا ہے۔ " else " Code block displayed on screen. "
            )
            .replace(Regex("[*#_`~>•]+"), " ")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isBlank()) return@runOnMain

        // Stop any active mic listening before speaking to prevent acoustic echo
        stopListening()

        // Match voice locale to Urdu or English if user hasn't locked a specific voice
        if (currentSettings.preferredVoiceName.isBlank()) {
            val matchedVoice = pickBestFemaleVoice(effectiveLang, preferOffline)
            if (matchedVoice != null) {
                runCatching { tts.voice = matchedVoice }
            } else {
                val targetLocale = when (effectiveLang) {
                    "ur" -> Locale.forLanguageTag("ur-PK")
                    "ru" -> Locale.forLanguageTag("en-IN")
                    else -> Locale.US
                }
                val res = tts.setLanguage(targetLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    if (effectiveLang == "ur") {
                        val hiRes = tts.setLanguage(Locale.forLanguageTag("hi-IN"))
                        if (hiRes == TextToSpeech.LANG_MISSING_DATA || hiRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                            tts.setLanguage(Locale.US)
                        }
                    } else {
                        tts.setLanguage(Locale.US)
                    }
                }
            }
        }

        tts.setSpeechRate(currentSettings.speechRate.coerceIn(0.6f, 1.6f))
        tts.setPitch(currentSettings.speechPitch.coerceIn(0.8f, 1.4f))

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentSettings.ttsVolume.coerceIn(0.1f, 1.0f))
        }
        val utteranceId = UUID.randomUUID().toString()
        _voiceState.value = VoiceState.SPEAKING
        val speakResult = runCatching {
            tts.speak(cleanText.take(3800), TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (speakResult == TextToSpeech.ERROR) {
            _audioLevel.value = 0f
            _voiceState.value = VoiceState.IDLE
            onVoiceError(
                if (prefersUrduErrors()) {
                    "آواز چلانے میں مسئلہ آیا۔ سیٹنگز میں اردو وائس پیک چیک کریں۔"
                } else {
                    "Text-to-Speech could not speak this reply."
                }
            )
        }
    }

    fun stopSpeaking() = runOnMain {
        runCatching { textToSpeech?.stop() }
        _audioLevel.value = 0f
        if (_voiceState.value == VoiceState.SPEAKING) {
            _voiceState.value = VoiceState.IDLE
        }
    }

    fun setExternalSpeakingState(speaking: Boolean) = runOnMain {
        if (speaking) {
            stopListening()
            _voiceState.value = VoiceState.SPEAKING
            _audioLevel.value = 0.55f
        } else {
            _audioLevel.value = 0f
            if (_voiceState.value == VoiceState.SPEAKING) {
                _voiceState.value = VoiceState.IDLE
            }
        }
    }

    fun startListening(
        languageMode: LanguageMode,
        wakeMode: Boolean = false,
        preferOffline: Boolean = currentSettings.offlineOnlyMode
    ) = runOnMain {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _sttAvailable.value = false
            onVoiceError(
                if (languageMode == LanguageMode.URDU || languageMode == LanguageMode.AUTO) {
                    "اس فون میں اسپیک ٹو ٹیکسٹ (Speech Recognition) موجود نہیں ہے۔ Google Speech Services انسٹال کریں۔"
                } else {
                    "No speech recognition engine found on this device. Install Google Speech Services or an offline voice pack."
                }
            )
            return@runOnMain
        }
        _sttAvailable.value = true

        // Interrupt TTS if currently speaking (voice barge-in)
        stopSpeaking()
        mainHandler.removeCallbacks(watchdogRunnable)
        destroyRecognizerImmediate()

        isWakeModeSession = wakeMode
        lastSttResultDelivered = false
        _partialTranscript.value = ""
        _audioLevel.value = 0f

        // Urdu-first recognition: AUTO & URDU listen in ur-PK so spoken Urdu is accurately transcribed!
        val localeTag = when (languageMode) {
            LanguageMode.URDU -> "ur-PK"
            LanguageMode.AUTO -> "ur-PK"
            LanguageMode.ROMAN_URDU -> "en-PK"
            LanguageMode.ENGLISH -> "en-US"
        }

        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Only prefer offline when Offline-Only mode is enabled or phone has no internet.
            // When online, allowing Google cloud STT dramatically improves Urdu accuracy!
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                if (wakeMode) 1200L else 1500L
            )
        }

        runCatching {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        runOnMain {
                            _voiceState.value = if (wakeMode) VoiceState.WAKE_LISTENING else VoiceState.LISTENING
                        }
                    }

                    override fun onBeginningOfSpeech() {
                        runOnMain { _audioLevel.value = 0.25f }
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                        _audioLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        runOnMain {
                            _audioLevel.value = 0.1f
                            if (!wakeMode && !lastSttResultDelivered) {
                                _voiceState.value = VoiceState.PROCESSING
                                mainHandler.removeCallbacks(watchdogRunnable)
                                mainHandler.postDelayed(watchdogRunnable, END_OF_SPEECH_WATCHDOG_MS)
                            }
                        }
                    }

                    override fun onError(error: Int) {
                        runOnMain {
                            mainHandler.removeCallbacks(watchdogRunnable)
                            lastSttResultDelivered = true
                            _audioLevel.value = 0f
                            _partialTranscript.value = ""
                            _voiceState.value = VoiceState.IDLE
                            if (wakeMode) {
                                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                                    onVoiceError(
                                        if (prefersUrduErrors()) {
                                            "\"Hey Baby\" کے لیے مائیک کی اجازت درکار ہے۔"
                                        } else {
                                            "Microphone permission is required for Hey Baby wake detection."
                                        }
                                    )
                                }
                                return@runOnMain
                            }
                            val friendlyMsg = mapRecognizerError(error, preferOffline)
                            if (friendlyMsg != null) {
                                onVoiceError(friendlyMsg)
                            }
                            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                                onSttSilence()
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        runOnMain {
                            mainHandler.removeCallbacks(watchdogRunnable)
                            lastSttResultDelivered = true
                            _audioLevel.value = 0f
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                            val best = matches.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                            _partialTranscript.value = ""
                            if (wakeMode) {
                                _voiceState.value = VoiceState.IDLE
                                val lower = best.lowercase(Locale.ROOT)
                                val hasWakePhrase = lower.contains("hey baby") ||
                                    lower.contains("hello baby") ||
                                    lower.contains("hi baby") ||
                                    lower.contains("baby ai") ||
                                    best.contains("بے بی") ||
                                    best.contains("ہے بے بی")
                                if (hasWakePhrase) {
                                    val stripped = best
                                        .replace(Regex("(?i)(?:hey|hello|hi)?\\s*baby(?:\\s+ai)?[,\\s]*"), "")
                                        .replace(Regex("(?:ہے|ہیلو)?\\s*بے بی(?:\\s*اے آئی)?[،,\\s]*"), "")
                                        .trim()
                                    val fallbackGreeting = if (languageMode == LanguageMode.URDU || languageMode == LanguageMode.AUTO) {
                                        "السلام علیکم بے بی"
                                    } else {
                                        "Hello Baby AI"
                                    }
                                    onTranscriptReady(stripped.ifBlank { fallbackGreeting }, true)
                                }
                            } else {
                                if (best.isNotBlank()) {
                                    _voiceState.value = VoiceState.PROCESSING
                                    onTranscriptReady(best, false)
                                } else {
                                    _voiceState.value = VoiceState.IDLE
                                    onVoiceError(
                                        if (prefersUrduErrors()) {
                                            "آواز صاف سنائی نہیں دی۔ دوبارہ بول کر کوشش کریں۔"
                                        } else {
                                            "I didn't catch that, please try speaking again."
                                        }
                                    )
                                }
                            }
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        runOnMain {
                            val partial = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                                .orEmpty()
                            if (partial.isNotBlank()) {
                                _partialTranscript.value = partial
                            }
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                startListening(recognizerIntent)
            }
        }.onFailure {
            Log.e(TAG, "Failed to start SpeechRecognizer", it)
            mainHandler.removeCallbacks(watchdogRunnable)
            _voiceState.value = VoiceState.IDLE
            onVoiceError(
                if (prefersUrduErrors()) {
                    "مائیک شروع نہیں ہو سکا: ${it.localizedMessage ?: "نامعلوم خرابی"}"
                } else {
                    "Microphone could not start: ${it.localizedMessage ?: "unknown error"}"
                }
            )
        }
    }

    fun stopListening() = runOnMain {
        mainHandler.removeCallbacks(watchdogRunnable)
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        }
        destroyRecognizerImmediate()
        _audioLevel.value = 0f
        _partialTranscript.value = ""
        if (_voiceState.value == VoiceState.LISTENING || _voiceState.value == VoiceState.WAKE_LISTENING) {
            _voiceState.value = VoiceState.IDLE
        }
    }

    fun setIdle() = runOnMain {
        mainHandler.removeCallbacks(watchdogRunnable)
        if (_voiceState.value == VoiceState.PROCESSING) {
            _voiceState.value = VoiceState.IDLE
        }
    }

    private fun destroyRecognizerImmediate() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun mapRecognizerError(code: Int, wasOfflinePreferred: Boolean): String? {
        val ur = prefersUrduErrors()
        return when (code) {
            SpeechRecognizer.ERROR_AUDIO ->
                if (ur) "آڈیو ریکارڈنگ میں خرابی ہے۔ مائیک چیک کریں۔"
                else "Audio recording error. Please check your microphone."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                if (ur) "مائیکروفون کی اجازت بند ہے۔ سیٹنگز میں جا کر آن کریں۔"
                else "Microphone permission is denied. Enable it in Settings."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                if (wasOfflinePreferred) {
                    if (ur) "آف لائن اردو وائس پیک موجود نہیں۔ انٹرنیٹ آن کریں یا سیٹنگز سے اردو پیک ڈاؤن لوڈ کریں۔"
                    else "Offline speech pack may be missing. Go online or download the Urdu offline voice pack in Settings."
                } else {
                    if (ur) "آواز پہچاننے کے لیے انٹرنیٹ کنکشن درکار ہے یا آف لائن اردو پیک ڈاؤن لوڈ کریں۔"
                    else "Network error during speech recognition. Check internet or install an offline voice pack."
                }
            SpeechRecognizer.ERROR_NO_MATCH ->
                if (ur) "آواز صاف سمجھ نہیں آئی۔ براہِ کرم دوبارہ بولیں۔"
                else "I couldn't hear a clear command. Try again."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                if (ur) "مائیک ابھی مصروف ہے، چند سیکنڈ بعد دوبارہ کوشش کریں۔"
                else "Microphone is busy right now. Wait a moment and retry."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                if (ur) "کوئی آواز نہیں آئی۔ مائیک دبا کر بولیں۔"
                else "No speech detected. Tap the mic and speak clearly."
            SpeechRecognizer.ERROR_SERVER ->
                if (ur) "اسپیچ سرور میں مسئلہ ہے۔ دوبارہ کوشش کریں یا آف لائن پیک انسٹال کریں۔"
                else "Speech recognizer returned an error. Retry or install an offline voice pack."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                if (ur) "اس فون میں اردو اسپیچ پیک موجود نہیں۔ سیٹنگز سے اردو پیک ڈاؤن لوڈ کریں۔"
                else "Urdu speech recognition pack is unavailable. Download it in Android Voice Settings."
            SpeechRecognizer.ERROR_CLIENT -> null
            else ->
                if (ur) "آواز کی پہچان میں خرابی (کوڈ $code)۔"
                else "Speech recognition error (code $code)."
        }
    }

    fun release() {
        mainHandler.removeCallbacks(watchdogRunnable)
        stopListening()
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        textToSpeech = null
        ttsInitialized = false
    }
}
