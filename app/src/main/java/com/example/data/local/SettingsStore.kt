package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.babyAiSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "baby_ai_settings")

enum class LanguageMode(val label: String, val shortLabel: String) {
    AUTO("Auto (EN / Roman Urdu / اردو)", "Auto"),
    ENGLISH("English", "EN"),
    ROMAN_URDU("Roman Urdu", "RU"),
    URDU("اردو (Urdu)", "اردو")
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class BabyAiSettings(
    val userName: String = "Rehman Khosa",
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val speechRate: Float = 0.98f,
    val speechPitch: Float = 1.06f,
    val preferredVoiceName: String = "",
    val ttsVolume: Float = 0.95f,
    val isMuted: Boolean = false,
    val autoSpeakReplies: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val offlineOnlyMode: Boolean = false,
    val memoryEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val localModelName: String = "",
    val localModelUri: String = "",
    val localModelSizeBytes: Long = 0L,
    val useNaturalCloudVoice: Boolean = true,
    val continuousVoiceMode: Boolean = false
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val PREFERRED_VOICE_NAME = stringPreferencesKey("preferred_voice_name")
        val TTS_VOLUME = floatPreferencesKey("tts_volume")
        val IS_MUTED = booleanPreferencesKey("is_muted")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_replies")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only_mode")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive_actions")
        val LOCAL_MODEL_NAME = stringPreferencesKey("local_model_name")
        val LOCAL_MODEL_URI = stringPreferencesKey("local_model_uri")
        val LOCAL_MODEL_SIZE = longPreferencesKey("local_model_size_bytes")
        val USE_NATURAL_CLOUD_VOICE = booleanPreferencesKey("use_natural_cloud_voice")
        val CONTINUOUS_VOICE_MODE = booleanPreferencesKey("continuous_voice_mode")
    }

    val settingsFlow: Flow<BabyAiSettings> = context.babyAiSettingsStore.data.map { prefs ->
        val langName = prefs[Keys.LANGUAGE_MODE] ?: LanguageMode.AUTO.name
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        BabyAiSettings(
            userName = prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: "Rehman Khosa",
            languageMode = runCatching { LanguageMode.valueOf(langName) }.getOrDefault(LanguageMode.AUTO),
            themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.DARK),
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 0.98f).coerceIn(0.6f, 1.6f),
            speechPitch = (prefs[Keys.SPEECH_PITCH] ?: 1.06f).coerceIn(0.8f, 1.4f),
            preferredVoiceName = prefs[Keys.PREFERRED_VOICE_NAME] ?: "",
            ttsVolume = (prefs[Keys.TTS_VOLUME] ?: 0.95f).coerceIn(0.1f, 1.0f),
            isMuted = prefs[Keys.IS_MUTED] ?: false,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            offlineOnlyMode = prefs[Keys.OFFLINE_ONLY] ?: false,
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            confirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: true,
            localModelName = prefs[Keys.LOCAL_MODEL_NAME] ?: "",
            localModelUri = prefs[Keys.LOCAL_MODEL_URI] ?: "",
            localModelSizeBytes = prefs[Keys.LOCAL_MODEL_SIZE] ?: 0L,
            useNaturalCloudVoice = prefs[Keys.USE_NATURAL_CLOUD_VOICE] ?: true,
            continuousVoiceMode = prefs[Keys.CONTINUOUS_VOICE_MODE] ?: false
        )
    }

    suspend fun updateUserName(name: String) {
        context.babyAiSettingsStore.edit { it[Keys.USER_NAME] = name.trim().ifBlank { "Rehman Khosa" } }
    }

    suspend fun updateLanguageMode(mode: LanguageMode) {
        context.babyAiSettingsStore.edit { it[Keys.LANGUAGE_MODE] = mode.name }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.babyAiSettingsStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateSpeechRate(rate: Float) {
        context.babyAiSettingsStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }

    suspend fun updateSpeechPitch(pitch: Float) {
        context.babyAiSettingsStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.8f, 1.4f) }
    }

    suspend fun updatePreferredVoice(name: String) {
        context.babyAiSettingsStore.edit { it[Keys.PREFERRED_VOICE_NAME] = name }
    }

    suspend fun updateTtsVolume(volume: Float) {
        context.babyAiSettingsStore.edit { it[Keys.TTS_VOLUME] = volume.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setMuted(muted: Boolean) {
        context.babyAiSettingsStore.edit { it[Keys.IS_MUTED] = muted }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.babyAiSettingsStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.babyAiSettingsStore.edit { it[Keys.WAKE_WORD] = enabled }
    }

    suspend fun setOfflineOnlyMode(enabled: Boolean) {
        context.babyAiSettingsStore.edit { it[Keys.OFFLINE_ONLY] = enabled }
    }

    suspend fun setMemoryEnabled(enabled: Boolean) {
        context.babyAiSettingsStore.edit { it[Keys.MEMORY_ENABLED] = enabled }
    }

    suspend fun setConfirmSensitiveActions(enabled: Boolean) {
        context.babyAiSettingsStore.edit { it[Keys.CONFIRM_SENSITIVE] = enabled }
    }

    suspend fun setLocalModel(name: String, uri: String, sizeBytes: Long) {
        context.babyAiSettingsStore.edit {
            it[Keys.LOCAL_MODEL_NAME] = name
            it[Keys.LOCAL_MODEL_URI] = uri
            it[Keys.LOCAL_MODEL_SIZE] = sizeBytes
        }
    }

    suspend fun clearLocalModel() {
        context.babyAiSettingsStore.edit {
            it[Keys.LOCAL_MODEL_NAME] = ""
            it[Keys.LOCAL_MODEL_URI] = ""
            it[Keys.LOCAL_MODEL_SIZE] = 0L
        }
    }

    suspend fun setUseNaturalCloudVoice(enabled: Boolean) {
        context.babyAiSettingsStore.edit { it[Keys.USE_NATURAL_CLOUD_VOICE] = enabled }
    }

    suspend fun setContinuousVoiceMode(enabled: Boolean) {
        context.babyAiSettingsStore.edit { it[Keys.CONTINUOUS_VOICE_MODE] = enabled }
    }
}
