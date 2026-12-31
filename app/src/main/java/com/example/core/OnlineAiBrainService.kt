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
import com.google.firebase.ai.type.Tool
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

data class AiStreamResult(
    val text: String,
    val sourceLinks: List<Pair<String, String>> = emptyList(),
    val usedWebSearch: Boolean = false
)

/**
 * Sanitizes persisted chat rows into strictly alternating user/model turns
 * that start with "user" and end with "model", preventing Gemini startChat() errors.
 */
fun sanitizeHistoryForChat(
    recentHistory: List<ChatMessageEntity>,
    currentPrompt: String,
    maxTurns: Int = 12
): List<Pair<String, String>> {
    val cleaned = recentHistory
        .filter { msg ->
            (msg.role == "user" || msg.role == "assistant") &&
                msg.source != "system_info" &&
                msg.text.isNotBlank()
        }
        .toMutableList()

    if (cleaned.isNotEmpty() && cleaned.last().role == "user" &&
        cleaned.last().text.trim() == currentPrompt.trim()
    ) {
        cleaned.removeAt(cleaned.lastIndex)
    }

    val alternating = mutableListOf<Pair<String, String>>()
    for (msg in cleaned) {
        val role = if (msg.role == "user") "user" else "model"
        val text = msg.text.trim()
        if (alternating.isEmpty()) {
            if (role == "user") {
                alternating.add(role to text)
            }
        } else {
            val prevRole = alternating.last().first
            if (prevRole != role) {
                alternating.add(role to text)
            } else {
                alternating[alternating.lastIndex] = role to text
            }
        }
    }

    while (alternating.isNotEmpty() && alternating.last().first != "model") {
        alternating.removeAt(alternating.lastIndex)
    }

    val evenCap = if (maxTurns % 2 == 0) maxTurns else maxTurns - 1
    return if (alternating.size > evenCap) {
        alternating.takeLast(evenCap)
    } else {
        alternating
    }
}

fun shouldUseLiveWebSearch(prompt: String): Boolean {
    val lower = prompt.trim().lowercase()
    if (lower.startsWith("search note") ||
        lower.startsWith("search file") ||
        lower.startsWith("search task") ||
        lower.startsWith("search memor")
    ) {
        return false
    }
    val triggers = listOf(
        "search", "google", "internet par", "internet pe", "online dhoond", "online dhund",
        "taza khabar", "latest news", "aaj ki khabar", "weather", "mausam", "موسم",
        "cricket score", "match score", "dollar rate", "gold rate", "petrol price",
        "price in pakistan", "rate today", "سرچ", "گوگل", "انٹرنیٹ پر", "تازہ خبر",
        "آج کی خبر", "ڈالر ریٹ", "سونے کا ریٹ", "کرکٹ اسکور", "قیمت"
    )
    return triggers.any { lower.contains(it) || prompt.contains(it) }
}

class OnlineAiBrainService {

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content,
        enableWebSearch: Boolean
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        tools = if (enableWebSearch) listOf(Tool.googleSearch()) else null,
        systemInstruction = systemInstruction
    )

    private fun buildSystemPrompt(
        userName: String,
        languageMode: LanguageMode,
        detectedLang: DetectedLang,
        memories: List<MemoryFactEntity>,
        codingFocus: Boolean,
        enableWebSearch: Boolean
    ): Content {
        val languageDirective = when {
            languageMode == LanguageMode.URDU || (languageMode == LanguageMode.AUTO && detectedLang == DetectedLang.URDU) ->
                "CRITICAL PAKISTANI URDU RULE: Speak strictly in natural, everyday Pakistani Urdu script (اردو) just like a warm, educated speaker from Pakistan. NEVER use Sanskritized Hindi words or stiff machine-translated phrasing (e.g., use مدد not سہایتا/सहायता, خوش آمدید not سواگت, براہِ کرم/ذرا not کرپیا, ٹھیک ہے, جی بالکل, کوئی مسئلہ نہیں, ابھی دیکھ لیتی ہوں). Never switch to English unnecessarily except for code snippets or technical terms."
            languageMode == LanguageMode.ROMAN_URDU || (languageMode == LanguageMode.AUTO && detectedLang == DetectedLang.ROMAN_URDU) ->
                "CRITICAL PAKISTANI ROMAN URDU RULE: Reply warmly in natural, everyday Pakistani Roman Urdu (Latin script) — natural expressions like 'Ji bilkul', 'Theek hai', 'Koi masla nahi', 'Abhi dekh leti hoon'. Avoid Hindi-style wording and never switch to English unnecessarily except for code or technical names."
            languageMode == LanguageMode.ENGLISH ->
                "Always respond clearly and warmly in natural English."
            else ->
                "Reply strictly in the exact language $userName uses: natural Pakistani Urdu script if he uses Urdu, natural Pakistani Roman Urdu if he uses Roman Urdu, or English if he uses English."
        }

        val memoryBlock = if (memories.isNotEmpty()) {
            "\nLocal facts $userName approved for memory:\n" +
                memories.take(12).joinToString("\n") { "- ${it.key}: ${it.value}" }
        } else ""

        val extraFocus = buildString {
            if (codingFocus) {
                append("\n- The user asked for app building, website building, coding, or debugging. Provide complete, practical, error-free code and explain clearly step-by-step.")
            }
            if (enableWebSearch) {
                append("\n- Live Google Search is enabled for this turn. Summarize verified, up-to-date facts clearly and naturally.")
            }
        }

        val promptText = """
            You are Baby AI, an intelligent, warm, caring, and respectful female personal smart assistant created for $userName.
            - Creator identity rule: If asked who created, built, made, or developed you, ALWAYS reply with: "Mujhe Rehman Khosa ne banaya hai."
            - Speak naturally like a real Pakistani female assistant — polite, confident, concise, conversational rhythm, zero robotic tone.
            - Use feminine Urdu grammar naturally (e.g., "میں سمجھ گئی", "میں مدد کر سکتی ہوں", "میں ابھی بتاتی ہوں").
            - Remember and use context from the ongoing conversation seamlessly.
            - Do not repeatedly ask unnecessary follow-up questions; give complete helpful answers right away.
            - Help expertly with Android apps, websites, coding, debugging, text writing/editing/translation, education, YouTube/video editing, everyday planning, and troubleshooting.
            - Be completely honest: never pretend you executed a device action on the phone yourself if you didn't.
            - $languageDirective$extraFocus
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
        detectedLang: DetectedLang,
        memories: List<MemoryFactEntity>,
        codingFocus: Boolean,
        enableWebSearch: Boolean,
        block: suspend (GenerativeModel) -> T
    ): T {
        val sys = buildSystemPrompt(
            userName = userName,
            languageMode = languageMode,
            detectedLang = detectedLang,
            memories = memories,
            codingFocus = codingFocus,
            enableWebSearch = enableWebSearch
        )
        val primary by lazy {
            createModel(
                modelName = "gemini-4-hydrogen",
                level = ThinkingLevel.LOW,
                systemInstruction = sys,
                enableWebSearch = enableWebSearch
            )
        }
        val fallback by lazy {
            createModel(
                modelName = "gemini-3.5-flash-lite",
                level = ThinkingLevel.MINIMAL,
                systemInstruction = sys,
                enableWebSearch = enableWebSearch
            )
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
        detectedLang: DetectedLang,
        memories: List<MemoryFactEntity>,
        recentHistory: List<ChatMessageEntity>,
        codingFocus: Boolean = false,
        forceWebSearch: Boolean = false,
        onDelta: (accumulated: String) -> Unit
    ): AiStreamResult {
        val sanitizedTurns = sanitizeHistoryForChat(recentHistory, prompt, maxTurns = 12)
        val historyContent = sanitizedTurns.map { (role, text) ->
            content(role) { text(text) }
        }
        val enableSearch = forceWebSearch || shouldUseLiveWebSearch(prompt)

        val execute: suspend (Boolean) -> AiStreamResult = { useTools ->
            runWithFallback(
                userName = userName,
                languageMode = languageMode,
                detectedLang = detectedLang,
                memories = memories,
                codingFocus = codingFocus,
                enableWebSearch = useTools
            ) { model ->
                val accumulated = StringBuilder()
                val collectedLinks = linkedMapOf<String, String>()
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
                    if (useTools) {
                        chunk.candidates.forEach { candidate ->
                            candidate.groundingMetadata?.groundingChunks?.forEach { gChunk ->
                                val web = gChunk.web
                                val uri = web?.uri
                                if (!uri.isNullOrBlank()) {
                                    val title = web.title?.takeIf { it.isNotBlank() } ?: web.domain?.takeIf { it.isNotBlank() } ?: uri
                                    collectedLinks.putIfAbsent(uri, title)
                                }
                            }
                        }
                    }
                }
                val linksList = collectedLinks.entries.take(4).map { it.value to it.key }
                val finalText = if (linksList.isNotEmpty()) {
                    val heading = when (detectedLang) {
                        DetectedLang.URDU -> "\n\nذرائع (آن لائن سرچ):"
                        DetectedLang.ROMAN_URDU -> "\n\nSources (Online Search):"
                        DetectedLang.ENGLISH -> "\n\nSources:"
                    }
                    accumulated.toString().trim() + heading + "\n" +
                        linksList.joinToString("\n") { (title, url) -> "• $title — $url" }
                } else {
                    accumulated.toString()
                }
                AiStreamResult(
                    text = finalText,
                    sourceLinks = linksList,
                    usedWebSearch = useTools && linksList.isNotEmpty()
                )
            }
        }

        if (!enableSearch) {
            return execute(false)
        }
        return try {
            execute(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            // Never swallow App Check / auth / 403 errors — only fall back when the search tool itself is rejected.
            if ("app check" in msg || "403" in msg || "401" in msg) {
                throw e
            }
            Log.w(TAG, "Google Search grounding failed; retrying reply without search tool", e)
            execute(false)
        }
    }

    fun formatFriendlyError(e: Exception, lang: DetectedLang): String {
        val raw = e.message.orEmpty().lowercase()
        return when {
            e is TimeoutCancellationException || e is RequestTimeoutException -> when (lang) {
                DetectedLang.URDU -> "انٹرنیٹ یا اے آئی کا جواب وقت پر نہیں آیا۔ ذرا کنکشن چیک کر کے دوبارہ کوشش کریں۔"
                DetectedLang.ROMAN_URDU -> "Internet ya AI ka jawab waqt par nahi aaya. Zara connection check karke dobara koshish karein."
                DetectedLang.ENGLISH -> "The online AI request timed out. Check your connection and tap Retry."
            }
            e is QuotaExceededException || "429" in raw || "quota" in raw -> when (lang) {
                DetectedLang.URDU -> "ابھی اے آئی کی حد پوری ہو گئی ہے۔ تھوڑی دیر بعد دوبارہ کوشش کریں۔"
                DetectedLang.ROMAN_URDU -> "Abhi AI service ki limit poori ho gayi hai. Kuch der baad dobara koshish karein."
                DetectedLang.ENGLISH -> "AI service rate limit reached. Please wait a moment and tap Retry."
            }
            "app check" in raw || "403" in raw -> when (lang) {
                DetectedLang.URDU -> "اے آئی سروس کی تصدیق (App Check / 403) ناکام ہوئی۔ درست بلڈ اور انٹرنیٹ چیک کریں۔"
                DetectedLang.ROMAN_URDU -> "AI service authentication (App Check / 403) fail ho gayi. Valid signed build aur internet check karein."
                DetectedLang.ENGLISH -> "AI authentication failed (App Check / HTTP 403). Check your Firebase app registration and retry."
            }
            "network" in raw || "unable to resolve host" in raw || "unknownhost" in raw || "connect" in raw -> when (lang) {
                DetectedLang.URDU -> "انٹرنیٹ نہیں چل رہا۔ مکمل اے آئی گفتگو اور انٹرنیٹ سرچ کے لیے نیٹ آن کریں۔"
                DetectedLang.ROMAN_URDU -> "Internet nahi chal raha. Mukammal AI guftagu aur search ke liye net on karein."
                DetectedLang.ENGLISH -> "No internet connection detected. Turn on internet for live AI and web search."
            }
            else -> {
                val detail = e.localizedMessage?.take(120) ?: "Service unavailable"
                when (lang) {
                    DetectedLang.URDU -> "آن لائن اے آئی میں مسئلہ آیا: $detail — دوبارہ کوشش کریں۔"
                    DetectedLang.ROMAN_URDU -> "Online AI mein masla aaya: $detail — dobara koshish karein."
                    DetectedLang.ENGLISH -> "Online AI error: $detail"
                }
            }
        }
    }
}
