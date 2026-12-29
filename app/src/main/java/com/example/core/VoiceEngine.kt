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

enum class VoiceState {
    IDLE,
    WAKE_LISTENING,
    LISTENING,
    PROCESSING,
    SPEAKING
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
    private val onVoiceError: (message: String) -> Unit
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

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f) // Normalized 0f..1f
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private val _sttAvailable = MutableStateFlow(
        SpeechRecognizer.isRecognitionAvailable(appContext)
    )
    val sttAvailable: StateFlow<Boolean> = _sttAvailable.asStateFlow()

    private val femaleNameHints = listOf(
        "female", "woman", "sfg", "tpd", "iol", "samantha", "karen", "victoria",
        "moira", "tessa", "aria", "jenny", "zira", "heera", "priya", "rhea", "sadia",
        "uzma", "aisha", "fema", "f0", "en-us-x-sfg", "en-us-x-tpf", "en-in-x-ahp",
        "ur-pk-x-cfn", "ur-pk-x-urm"
    )

    init {
        initTts()
    }

    private fun initTts() {
        runCatching {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsInitialized = true
                    _ttsReady.value = true
                    setupTtsListener()
                    refreshVoices()
                    applyVoiceSettings(currentSettings)
                } else {
                    Log.w(TAG, "TTS initialization returned status=$status")
                    _ttsReady.value = false
                }
            }
        }.onFailure {
            Log.e(TAG, "Failed to initialize TextToSpeech", it)
            _ttsReady.value = false
        }
    }

    private fun setupTtsListener() {
        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _voiceState.value = VoiceState.SPEAKING
            }

            override fun onDone(utteranceId: String?) {
                _audioLevel.value = 0f
                if (_voiceState.value == VoiceState.SPEAKING) {
                    _voiceState.value = VoiceState.IDLE
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _audioLevel.value = 0f
                if (_voiceState.value == VoiceState.SPEAKING) {
                    _voiceState.value = VoiceState.IDLE
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                _audioLevel.value = 0f
                if (_voiceState.value == VoiceState.SPEAKING) {
                    _voiceState.value = VoiceState.IDLE
                }
            }
        })
    }

    fun refreshVoices() {
        val tts = textToSpeech ?: return
        if (!ttsInitialized) return
        val voices = runCatching { tts.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        availableRawVoices = voices

        val mapped = voices
            .filter { voice ->
                val lang = voice.locale.language.lowercase()
                lang == "ur" || lang == "en" || lang == "hi"
            }
            .sortedWith(
                compareByDescending<Voice> { it.locale.language == "ur" }
                    .thenByDescending { !it.isNetworkConnectionRequired }
                    .thenByDescending { isLikelyFemaleVoice(it) }
                    .thenBy { it.locale.toLanguageTag() }
            )
            .take(40)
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
        val lowerName = voice.name.lowercase()
        val features = voice.features?.joinToString(" ")?.lowercase().orEmpty()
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
            pickBestFemaleVoice(preferredLangTag = null)
        }
        if (selectedVoice != null) {
            runCatching { tts.voice = selectedVoice }
        }
    }

    private fun pickBestFemaleVoice(preferredLangTag: String?): Voice? {
        val wantUrdu = preferredLangTag == "ur"
        val wantRomanOrEn = preferredLangTag == "en" || preferredLangTag == "ru"

        val candidates = availableRawVoices
            .filter { voice ->
                val lang = voice.locale.language.lowercase()
                when {
                    wantUrdu -> lang == "ur" || lang == "hi"
                    wantRomanOrEn -> lang == "en"
                    else -> lang == "en" || lang == "ur"
                }
            }
        return candidates
            .sortedWith(
                compareByDescending<Voice> { !it.isNetworkConnectionRequired }
                    .thenByDescending { isLikelyFemaleVoice(it) }
                    .thenByDescending {
                        if (wantUrdu) it.locale.language == "ur" else it.locale.country == "IN" || it.locale.country == "US"
                    }
            )
            .firstOrNull()
    }

    fun speak(rawText: String, languageTag: String = "en", forceSpeak: Boolean = false) {
        val tts = textToSpeech
        if (!forceSpeak && (currentSettings.isMuted || !currentSettings.autoSpeakReplies)) return
        if (!ttsInitialized || tts == null) {
            onVoiceError("Text-to-Speech engine is still starting or unavailable on this device.")
            return
        }

        // Clean markdown symbols so speech sounds warm and natural
        val cleanText = rawText
            .replace(Regex("```[\\s\\S]*?```"), " Code block displayed on screen. ")
            .replace(Regex("[*#_`~>]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleanText.isBlank()) return

        // Stop any active mic listening before speaking to prevent acoustic echo
        stopListening()

        // Match voice locale to Urdu or English if user hasn't locked a specific voice
        if (currentSettings.preferredVoiceName.isBlank()) {
            val matchedVoice = pickBestFemaleVoice(languageTag)
            if (matchedVoice != null) {
                runCatching { tts.voice = matchedVoice }
            } else {
                val targetLocale = when (languageTag) {
                    "ur" -> Locale.forLanguageTag("ur-PK")
                    else -> Locale.US
                }
                val res = tts.setLanguage(targetLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.US)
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
        val speakResult = tts.speak(cleanText.take(3800), TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (speakResult == TextToSpeech.ERROR) {
            _audioLevel.value = 0f
            _voiceState.value = VoiceState.IDLE
            onVoiceError("Text-to-Speech could not speak this reply.")
        }
    }

    fun stopSpeaking() {
        runCatching { textToSpeech?.stop() }
        _audioLevel.value = 0f
        if (_voiceState.value == VoiceState.SPEAKING) {
            _voiceState.value = VoiceState.IDLE
        }
    }

    fun startListening(languageMode: LanguageMode, wakeMode: Boolean = false) = runOnMain {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _sttAvailable.value = false
            onVoiceError("No speech recognition engine found on this device. Install Google Speech Services or an offline voice pack.")
            return@runOnMain
        }
        _sttAvailable.value = true

        // Interrupt TTS if currently speaking (true voice barge-in!)
        stopSpeaking()
        destroyRecognizerImmediate()

        isWakeModeSession = wakeMode
        _partialTranscript.value = ""
        _audioLevel.value = 0f

        val localeTag = when (languageMode) {
            LanguageMode.URDU -> "ur-PK"
            LanguageMode.ROMAN_URDU -> "en-PK"
            LanguageMode.ENGLISH -> "en-US"
            LanguageMode.AUTO -> "en-US"
        }

        val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            if (wakeMode) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
        }

        runCatching {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _voiceState.value = if (wakeMode) VoiceState.WAKE_LISTENING else VoiceState.LISTENING
                    }

                    override fun onBeginningOfSpeech() {
                        _audioLevel.value = 0.25f
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // SpeechRecognizer rmsdB roughly spans -2..10
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                        _audioLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _audioLevel.value = 0.1f
                        if (!wakeMode) {
                            _voiceState.value = VoiceState.PROCESSING
                        }
                    }

                    override fun onError(error: Int) {
                        _audioLevel.value = 0f
                        _voiceState.value = VoiceState.IDLE
                        if (wakeMode) {
                            // Silence/no-match errors are expected during wake polling — never spam errors
                            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                                onVoiceError("Microphone permission is required for Hey Baby wake detection.")
                            }
                            return
                        }
                        val friendlyMsg = mapRecognizerError(error)
                        if (friendlyMsg != null) {
                            onVoiceError(friendlyMsg)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _audioLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val best = matches.firstOrNull()?.trim().orEmpty()
                        _partialTranscript.value = ""
                        if (wakeMode) {
                            _voiceState.value = VoiceState.IDLE
                            val lower = best.lowercase()
                            if (lower.contains("hey baby") || lower.contains("hello baby") || lower.contains("hi baby") || lower.contains("baby ai")) {
                                val stripped = best.replace(
                                    Regex("(?i)(?:hey|hello|hi)?\\s*baby(?:\\s+ai)?[,\\s]*"),
                                    ""
                                ).trim()
                                onTranscriptReady(stripped.ifBlank { "Hello Baby AI" }, true)
                            }
                        } else {
                            if (best.isNotBlank()) {
                                _voiceState.value = VoiceState.PROCESSING
                                onTranscriptReady(best, false)
                            } else {
                                _voiceState.value = VoiceState.IDLE
                                onVoiceError("I didn't catch that, please try speaking again.")
                            }
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                startListening(recognizerIntent)
            }
        }.onFailure {
            Log.e(TAG, "Failed to start SpeechRecognizer", it)
            _voiceState.value = VoiceState.IDLE
            onVoiceError("Microphone could not start: ${it.localizedMessage ?: "unknown error"}")
        }
    }

    fun stopListening() = runOnMain {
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

    fun setIdle() {
        if (_voiceState.value == VoiceState.PROCESSING) {
            _voiceState.value = VoiceState.IDLE
        }
    }

    private fun destroyRecognizerImmediate() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun mapRecognizerError(code: Int): String? = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Please check your microphone."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is denied. Enable it in Settings."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Offline speech pack may be missing for this language. Download it in Android Voice Settings."
        SpeechRecognizer.ERROR_NO_MATCH -> "I couldn't hear a clear command. Try again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microphone is busy right now. Wait a moment and retry."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the mic and speak clearly."
        SpeechRecognizer.ERROR_SERVER -> "Speech recognizer returned an error. Ensure an offline voice pack is installed."
        SpeechRecognizer.ERROR_CLIENT -> null
        else -> "Speech recognition error (code $code)."
    }

    fun release() {
        stopListening()
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        textToSpeech = null
        ttsInitialized = false
    }
}
