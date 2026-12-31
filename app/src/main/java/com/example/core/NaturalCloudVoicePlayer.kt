package com.example.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "NaturalCloudVoice"
private const val CLOUD_TTS_TIMEOUT_MS = 18_000L
private const val DEFAULT_PCM_SAMPLE_RATE = 24_000

/**
 * Generates and plays realistic, warm, natural female Pakistani Urdu speech
 * via Firebase AI Logic (gemini-3.1-flash-tts-preview) when online.
 * Falls back cleanly to Android offline TextToSpeech on any error or timeout.
 */
class NaturalCloudVoicePlayer {

    @OptIn(PublicPreviewAPI::class)
    private val ttsModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(voiceName = "Aoede"),
                    languageCode = "ur-PK"
                )
            }
        )
    }

    private val trackLock = Any()

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var stopRequested = false

    suspend fun speakWithGeminiTts(
        rawText: String,
        languageTag: String,
        volume: Float,
        onPlaybackStarted: () -> Unit,
        onPlaybackFinished: () -> Unit
    ): Result<Unit> = runCatching {
        stopRequested = false
        val spokenText = cleanForNaturalSpeech(rawText, languageTag)
        if (spokenText.isBlank()) {
            onPlaybackFinished()
            return@runCatching
        }

        // Send only the clean reply text to the TTS model so it never reads instructions aloud.
        val response = withTimeout(CLOUD_TTS_TIMEOUT_MS) {
            ttsModel.generateContent(spokenText)
        }

        if (stopRequested) return@runCatching

        val audioPart = response.inlineDataParts.firstOrNull {
            it.mimeType.startsWith("audio/", ignoreCase = true)
        } ?: throw IllegalStateException("No audio returned from cloud voice model.")

        val bytes = audioPart.inlineData
        if (bytes.isEmpty()) {
            throw IllegalStateException("Cloud voice returned empty audio data.")
        }

        val (pcmBytes, sampleRate) = decodeToPcm16Mono(bytes, audioPart.mimeType)
        if (pcmBytes.size < 2) {
            throw IllegalStateException("Cloud voice returned too little audio data.")
        }
        if (stopRequested) return@runCatching

        withContext(Dispatchers.IO) {
            playPcm16Mono(
                pcmBytes = pcmBytes,
                sampleRate = sampleRate,
                volume = volume.coerceIn(0.1f, 1.0f),
                onPlaybackStarted = onPlaybackStarted,
                onPlaybackFinished = onPlaybackFinished
            )
        }
    }.onFailure { err ->
        if (err is CancellationException) throw err
        Log.w(TAG, "Cloud female TTS unavailable; falling back to device TTS", err)
    }

    fun stop() {
        stopRequested = true
        val track = synchronized(trackLock) {
            val current = activeTrack
            activeTrack = null
            current
        }
        if (track != null) {
            releaseTrackSafely(track)
        }
    }

    private fun releaseTrackSafely(track: AudioTrack) {
        runCatching {
            if (track.state == AudioTrack.STATE_INITIALIZED &&
                track.playState == AudioTrack.PLAYSTATE_PLAYING
            ) {
                track.pause()
                track.flush()
                track.stop()
            }
        }
        runCatching { track.release() }
    }

    private fun cleanForNaturalSpeech(rawText: String, languageTag: String): String {
        val codeReplacement = when (languageTag) {
            "ur" -> " کوڈ میں نے اسکرین پر لکھ دیا ہے۔ "
            "ru" -> " Code maine screen par likh diya hai. "
            else -> " I have shown the code on screen. "
        }
        return rawText
            .replace(Regex("```[\\s\\S]*?```"), codeReplacement)
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("[*#_`~>•|]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1200) // Keep latency crisp on Infinix Hot 40i / mobile networks
    }

    private fun decodeToPcm16Mono(bytes: ByteArray, mimeType: String): Pair<ByteArray, Int> {
        val parsedRate = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE)
            .find(mimeType)?.groupValues?.get(1)?.toIntOrNull()
            ?.coerceIn(8_000, 48_000)
            ?: DEFAULT_PCM_SAMPLE_RATE

        // Detect RIFF/WAVE header so we strip header cleanly and extract actual sample rate
        if (bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            val wavRate = ByteBuffer.wrap(bytes, 24, 4).order(ByteOrder.LITTLE_ENDIAN).int
                .takeIf { it in 8_000..48_000 } ?: parsedRate
            // Locate "data" chunk safely rather than assuming fixed 44-byte offset
            var offset = 12
            while (offset + 8 <= bytes.size) {
                val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(bytes, offset + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (chunkId == "data" && chunkSize > 0 && offset + 8 + chunkSize <= bytes.size) {
                    val pcm = bytes.copyOfRange(offset + 8, offset + 8 + chunkSize)
                    return pcm to wavRate
                }
                if (chunkSize < 0) break
                offset += 8 + chunkSize + (chunkSize and 1)
            }
            return bytes.copyOfRange(44, bytes.size) to wavRate
        }

        // Raw signed 16-bit little-endian PCM (e.g., audio/L16;codec=pcm;rate=24000)
        return bytes to parsedRate
    }

    private fun playPcm16Mono(
        pcmBytes: ByteArray,
        sampleRate: Int,
        volume: Float,
        onPlaybackStarted: () -> Unit,
        onPlaybackFinished: () -> Unit
    ) {
        // Ensure even byte count for 16-bit signed PCM frames
        val evenLength = pcmBytes.size and 1.inv()
        if (evenLength < 2) return

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            throw IllegalStateException("AudioTrack buffer size unavailable for sampleRate=$sampleRate")
        }
        val safeMinBuf = minBuf.coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(safeMinBuf * 2)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            throw IllegalStateException("AudioTrack failed to initialize.")
        }

        val registered = synchronized(trackLock) {
            if (stopRequested) {
                false
            } else {
                activeTrack = track
                true
            }
        }
        if (!registered) {
            runCatching { track.release() }
            return
        }

        try {
            track.setVolume(volume)
            track.play()
            onPlaybackStarted()

            val stream = ByteArrayInputStream(pcmBytes, 0, evenLength)
            val chunk = ByteArray(safeMinBuf)
            while (!stopRequested) {
                val read = stream.read(chunk)
                if (read <= 0) break
                val alignedRead = read and 1.inv()
                if (alignedRead <= 0) break
                val written = synchronized(trackLock) {
                    if (activeTrack !== track || stopRequested) {
                        -1
                    } else {
                        runCatching { track.write(chunk, 0, alignedRead) }.getOrDefault(-1)
                    }
                }
                if (written < 0) break
            }
            if (!stopRequested) {
                runCatching { Thread.sleep(160) }
            }
        } finally {
            val shouldRelease = synchronized(trackLock) {
                if (activeTrack === track) {
                    activeTrack = null
                    true
                } else {
                    false
                }
            }
            if (shouldRelease) {
                releaseTrackSafely(track)
            }
            if (!stopRequested) {
                onPlaybackFinished()
            }
        }
    }
}
