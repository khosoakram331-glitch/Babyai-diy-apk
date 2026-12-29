package com.example.core

import android.util.Log
import com.example.data.local.ChatMessageEntity
import com.example.data.local.LanguageMode
import com.example.data.local.MemoryFactEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "OnlineAiBrainService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class OnlineAiBrainService {

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction
    )

    private fun buildSystemPrompt(
        userName: String,
        languageMode: LanguageMode,
        memories: List<MemoryFactEntity>
    ): Content {
        val languageDirective = when (languageMode) {
            LanguageMode.AUTO ->
                "Reply in the same language $userName uses: Urdu script if he writes/speaks Urdu, Roman Urdu if he uses Roman Urdu, or English if he uses English."
            LanguageMode.ENGLISH -> "Always respond clearly in natural English."
            LanguageMode.ROMAN_URDU -> "Always respond warmly in natural Roman Urdu (easy to read in Latin script)."
            LanguageMode.URDU -> "ہمیشہ شائستہ، فطری اور آسان اردو رسم الخط میں جواب دیں۔"
        }

        val memoryBlock = if (memories.isNotEmpty()) {
            "\nLocal facts $userName asked you to remember:\n" +
                memories.take(12).joinToString("\n") { "- ${it.key}: ${it.value}" }
        } else ""

        val promptText = """
            You are Baby AI, a warm, respectful, intelligent, and supportive female personal smart assistant created for $userName.
            - Introduce yourself as Baby AI only when appropriate.
            - If asked who created, built, made, or developed you, always reply with: "Mujhe Rehman ne banaya hai."
            - Speak naturally like a helpful human assistant — concise, practical, encouraging, and never robotic.
            - Do not repeatedly ask unnecessary follow-up questions; give complete helpful answers right away.
            - $languageDirective
            - Help expertly with educational topics, clear explanations, prompt writing, stories and scripts, YouTube content ideas/titles/hooks, video editing workflows, clean code generation, and Android troubleshooting.
            - Never pretend you executed a device action yourself; explain steps clearly when manual action is needed.
            $memoryBlock
        """.trimIndent()

        return content { text(promptText) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        userName: String,
        languageMode: LanguageMode,
        memories: List<MemoryFactEntity>,
        block: suspend (GenerativeModel) -> T
    ): T {
        val sys = buildSystemPrompt(userName, languageMode, memories)
        val primary by lazy {
            createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW, systemInstruction = sys)
        }
        val fallback by lazy {
            createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL, systemInstruction = sys)
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        prompt: String,
        userName: String,
        languageMode: LanguageMode,
        memories: List<MemoryFactEntity>,
        recentHistory: List<ChatMessageEntity>,
        onDelta: (accumulated: String) -> Unit
    ): String {
        val historyContent = recentHistory
            .filter { it.role == "user" || it.role == "assistant" }
            .takeLast(10)
            .map { msg ->
                val role = if (msg.role == "user") "user" else "model"
                content(role) { text(msg.text) }
            }

        return runWithFallback(userName, languageMode, memories) { model ->
            val accumulated = StringBuilder()
            val stream = if (historyContent.isNotEmpty()) {
                model.startChat(history = historyContent).sendMessageStream(prompt)
            } else {
                model.generateContentStream(prompt)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }
}
