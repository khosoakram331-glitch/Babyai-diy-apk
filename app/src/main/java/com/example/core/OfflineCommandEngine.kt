package com.example.core

import com.example.data.local.LanguageMode
import com.example.data.local.MemoryFactEntity
import com.example.data.local.NoteEntity
import com.example.data.local.TaskReminderEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DetectedLang(val tag: String) {
    ENGLISH("en"),
    ROMAN_URDU("ru"),
    URDU("ur")
}

sealed interface PendingSensitiveAction {
    val title: String
    val description: String

    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val label: String,
        override val title: String = "Set Alarm",
        override val description: String
    ) : PendingSensitiveAction

    data class SetTimer(
        val seconds: Int,
        val label: String,
        override val title: String = "Set Timer",
        override val description: String
    ) : PendingSensitiveAction

    data class LaunchApp(
        val app: InstalledAppInfo,
        override val title: String = "Open App",
        override val description: String
    ) : PendingSensitiveAction

    data class OpenSettings(
        val shortcut: SettingsShortcut,
        override val title: String = "Open Settings",
        override val description: String
    ) : PendingSensitiveAction

    data class ToggleFlashlight(
        val enable: Boolean,
        override val title: String = "Flashlight",
        override val description: String
    ) : PendingSensitiveAction

    data object ClearHistory : PendingSensitiveAction {
        override val title: String = "Clear Chat History"
        override val description: String = "This will permanently remove all saved offline conversations."
    }

    data object ClearMemory : PendingSensitiveAction {
        override val title: String = "Reset Local Memory"
        override val description: String = "This will delete all personal facts Baby AI remembered locally."
    }
}

sealed interface CommandOutcome {
    data class Handled(
        val reply: String,
        val source: String,
        val language: DetectedLang,
        val saveNote: Pair<String, String>? = null,
        val saveTask: Pair<String, Boolean>? = null, // title to isReminder
        val saveMemory: Pair<String, String>? = null,
        val triggerFileSearch: Boolean = false,
        val openNotificationAccess: Boolean = false,
        val adjustVolumeDirection: Int? = null,
        val switchLanguageMode: LanguageMode? = null,
        val openBuiltInCalculator: Boolean = false,
        val webSearchBrowserQuery: String? = null
    ) : CommandOutcome

    data class ConfirmRequired(
        val action: PendingSensitiveAction,
        val previewReply: String,
        val language: DetectedLang
    ) : CommandOutcome

    data class PassToAiBrain(
        val language: DetectedLang,
        val effectivePrompt: String = "",
        val codingFocus: Boolean = false,
        val forceWebSearch: Boolean = false
    ) : CommandOutcome
}

class OfflineCommandEngine(
    private val deviceActions: DeviceActionsHelper
) {
    private val romanUrduHints = listOf(
        "kya", "hai", "hain", "karo", "kholo", "batao", "mera", "mere", "meri", "yaad",
        "likho", "waqt", "tareekh", "aaj", "subah", "shaam", "raat", "shukriya", "theek",
        "madad", "kaise", "kaisi", "naam", "kitna", "kitne", "salam", "assalam", "walaikum",
        "bhai", "dost", "chalo", "band", "awaz", "roshni", "dhundo", "mujhe", "hum",
        "kese", "sunao", "bata", "samjhao", "haan", "nahi", "nhi", "acha", "achha", "ji",
        "shuru", "rok", "chup", "haal", "khabar", "zyada", "abhi", "kal", "parso", "hoon",
        "tum", "aap", "main", "mein", "aur", "lekin", "kyun", "kahan", "kab", "konsa", "kaun"
    )

    fun detectLanguage(text: String, mode: LanguageMode): DetectedLang {
        return when (mode) {
            LanguageMode.ENGLISH -> DetectedLang.ENGLISH
            LanguageMode.ROMAN_URDU -> DetectedLang.ROMAN_URDU
            LanguageMode.URDU -> DetectedLang.URDU
            LanguageMode.AUTO -> {
                if (text.any { it in '\u0600'..'\u06FF' }) {
                    DetectedLang.URDU
                } else {
                    val words = text.lowercase().split(Regex("\\W+"))
                    val matches = words.count { it in romanUrduHints }
                    if (matches >= 1) DetectedLang.ROMAN_URDU else DetectedLang.ENGLISH
                }
            }
        }
    }

    fun process(
        rawInput: String,
        userName: String,
        languageMode: LanguageMode,
        confirmSensitive: Boolean,
        memoryEnabled: Boolean,
        existingMemories: List<MemoryFactEntity>,
        existingNotes: List<NoteEntity>,
        existingTasks: List<TaskReminderEntity>
    ): CommandOutcome {
        // Strip leading wake prefix ("Baby,", "Hey Baby,", "بے بی،") cleanly
        val stripped = rawInput.trim()
            .replace(Regex("^(?i)(?:hey|hello|hi|sun|suno|oye)?\\s*baby(?:\\s+ai)?[,\\s:!]+"), "")
            .replace(Regex("^(?:ہے|ہیلو|سنو|اے)?\\s*بے بی(?:\\s*اے آئی)?[،,\\s:!]+"), "")
            .trim()
        val text = if (stripped.isNotBlank()) stripped else rawInput.trim()
        val lower = text.lowercase()
        val lang = detectLanguage(text, languageMode)

        // 0. Language Switching Voice Commands ("Baby, Urdu mein mujh se baat karo")
        extractLanguageSwitch(lower, text)?.let { targetMode ->
            val reply = when (targetMode) {
                LanguageMode.URDU ->
                    "جی بالکل $userName! اب میں آپ سے قدرتی پاکستانی اردو میں بات کروں گی۔ بتائیں کیا حال ہے اور کیا مدد کروں؟"
                LanguageMode.ROMAN_URDU ->
                    "Ji bilkul $userName! Ab main aapse aasaan Pakistani Roman Urdu mein baat karungi. Boliye kya kaam hai?"
                LanguageMode.ENGLISH ->
                    "Sure $userName! I've switched to English. How can I help you?"
                LanguageMode.AUTO ->
                    "جی بالکل $userName! اب میں خود پہچان کر اردو، رومن اردو یا انگلش میں جواب دوں گی۔"
            }
            val replyLang = when (targetMode) {
                LanguageMode.URDU, LanguageMode.AUTO -> DetectedLang.URDU
                LanguageMode.ROMAN_URDU -> DetectedLang.ROMAN_URDU
                LanguageMode.ENGLISH -> DetectedLang.ENGLISH
            }
            return CommandOutcome.Handled(
                reply = reply,
                source = "offline_cmd",
                language = replyLang,
                switchLanguageMode = targetMode
            )
        }

        // 1. Greeting & Self-introduction
        if (matchesGreeting(lower)) {
            val reply = when (lang) {
                DetectedLang.URDU ->
                    "وعلیکم السلام $userName! میں بے بی اے آئی ہوں۔ بتائیں، آج کیا حال چال ہیں اور میں آپ کی کیا مدد کروں؟"
                DetectedLang.ROMAN_URDU ->
                    "Wa Alaikum Assalam $userName! Main Baby AI hoon. Boliye, aaj kya kaam hai — main hazir hoon!"
                DetectedLang.ENGLISH ->
                    "Hello $userName! I'm Baby AI, your personal assistant. How can I help you today?"
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
        }

        // 1b. Creator Attribution (Exact required response)
        if (matchesCreatorQuery(lower, text)) {
            return CommandOutcome.Handled("Mujhe Rehman Khosa ne banaya hai.", "offline_cmd", lang)
        }

        if (lower.contains("who are you") || lower.contains("your name") || lower.contains("tum kaun ho") || lower.contains("apna naam") || text.contains("تم کون ہو")) {
            val reply = when (lang) {
                DetectedLang.URDU ->
                    "میرا نام بے بی اے آئی ہے۔ مجھے رحمان کھوسہ نے بنایا ہے۔ میں اردو، رومن اردو اور انگلش سمجھتی ہوں، آن لائن اور آف لائن دونوں طریقوں سے آپ کی مدد کے لیے حاضر ہوں۔"
                DetectedLang.ROMAN_URDU ->
                    "Mera naam Baby AI hai! Mujhe Rehman Khosa ne banaya hai. Main Pakistani Urdu, Roman Urdu aur English mein baat karti hoon aur aapke roz ke kaamon mein madad ke liye tayar hoon."
                DetectedLang.ENGLISH ->
                    "I'm Baby AI, created by Rehman Khosa. I speak Pakistani Urdu, Roman Urdu, and English, and work with both online AI and offline phone utilities."
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
        }

        // 1c. Explicit Web Search Command ("Baby, internet par search karo ...")
        extractWebSearchQuery(text)?.let { query ->
            return CommandOutcome.PassToAiBrain(
                language = lang,
                effectivePrompt = query,
                forceWebSearch = true
            )
        }

        // 1d. Explicit App / Website / Coding / Debugging Commands
        if (matchesCodingOrAppBuilderQuery(lower, text)) {
            return CommandOutcome.PassToAiBrain(
                language = lang,
                effectivePrompt = text,
                codingFocus = true
            )
        }

        // 1e. Open Calculator (external app if installed, else built-in calculator fallback)
        if (matchesOpenCalculator(lower, text)) {
            val calcApp = deviceActions.findAppByQuery("calculator")
                ?: deviceActions.findAppByQuery("calc")
            return if (calcApp != null) {
                val action = PendingSensitiveAction.LaunchApp(
                    app = calcApp,
                    description = when (lang) {
                        DetectedLang.URDU -> "کیا ${calcApp.label} کھول دوں؟"
                        DetectedLang.ROMAN_URDU -> "${calcApp.label} khol doon?"
                        DetectedLang.ENGLISH -> "Open ${calcApp.label}?"
                    }
                )
                if (confirmSensitive) {
                    val preview = when (lang) {
                        DetectedLang.URDU -> "جی بالکل! ${calcApp.label} کھولنے کے لیے ذرا تصدیق کر دیں۔"
                        DetectedLang.ROMAN_URDU -> "Ji bilkul! ${calcApp.label} kholne ke liye confirm kar dein."
                        DetectedLang.ENGLISH -> "Please confirm opening ${calcApp.label}."
                    }
                    CommandOutcome.ConfirmRequired(action, preview, lang)
                } else {
                    deviceActions.launchApp(calcApp.packageName)
                    val msg = when (lang) {
                        DetectedLang.URDU -> "جی بالکل، کیلکولیٹر کھول رہی ہوں۔"
                        DetectedLang.ROMAN_URDU -> "Ji bilkul, Calculator khol rahi hoon."
                        DetectedLang.ENGLISH -> "Opening Calculator."
                    }
                    CommandOutcome.Handled(msg, "offline_cmd", lang)
                }
            } else {
                val msg = when (lang) {
                    DetectedLang.URDU -> "فون کی الگ کیلکولیٹر ایپ نہیں ملی، اس لیے میں اپنا بلٹ اِن کیلکولیٹر کھول رہی ہوں۔"
                    DetectedLang.ROMAN_URDU -> "Alag Calculator app nahi mili, is liye main Baby AI ka apna Calculator khol rahi hoon."
                    DetectedLang.ENGLISH -> "No separate Calculator app found — opening Baby AI's built-in Calculator."
                }
                CommandOutcome.Handled(msg, "offline_calc", lang, openBuiltInCalculator = true)
            }
        }

        // 2. Date & Time (Offline)
        if (matchesTimeQuery(lower, text)) {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            val reply = when (lang) {
                DetectedLang.URDU -> "ابھی وقت ہے $timeStr۔"
                DetectedLang.ROMAN_URDU -> "Abhi waqt $timeStr hua hai, $userName."
                DetectedLang.ENGLISH -> "It's currently $timeStr, $userName."
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
        }

        if (matchesDateQuery(lower, text)) {
            val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
            val reply = when (lang) {
                DetectedLang.URDU -> "آج کی تاریخ ہے $dateStr۔"
                DetectedLang.ROMAN_URDU -> "Aaj $dateStr hai, $userName."
                DetectedLang.ENGLISH -> "Today is $dateStr, $userName."
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
        }

        // 3. Offline Calculator
        MathEvaluator.tryEvaluateNatural(text)?.let { math ->
            val reply = when (lang) {
                DetectedLang.URDU -> "${math.expression} کا جواب ${math.formatted} ہے۔"
                DetectedLang.ROMAN_URDU -> "${math.expression} ka jawab ${math.formatted} hai."
                DetectedLang.ENGLISH -> "${math.expression} equals ${math.formatted}."
            }
            return CommandOutcome.Handled(reply, "offline_calc", lang)
        }

        // 4. Save Memory Fact Locally
        if (memoryEnabled) {
            extractMemory(text)?.let { (k, v) ->
                val reply = when (lang) {
                    DetectedLang.URDU -> "جی $userName، میں نے یہ بات لوکل میموری میں محفوظ کر لی ہے۔"
                    DetectedLang.ROMAN_URDU -> "Ji $userName, maine yaad rakh liya hai: $v"
                    DetectedLang.ENGLISH -> "Got it, $userName! I saved that locally in my memory: $v"
                }
                return CommandOutcome.Handled(reply, "offline_memory", lang, saveMemory = k to v)
            }
        }

        // 5. Recall Local Memory
        if (lower.contains("what do you remember") || lower.contains("my memory") || lower.contains("kya yaad hai") || lower.contains("mere bare mein") || text.contains("کیا یاد ہے")) {
            val reply = if (existingMemories.isEmpty()) {
                when (lang) {
                    DetectedLang.URDU -> "ابھی تک میرے پاس کوئی ذاتی بات محفوظ نہیں ہے۔ آپ کہہ سکتے ہیں: یاد رکھنا کہ..."
                    DetectedLang.ROMAN_URDU -> "Abhi mere paas kuch khaas saved nahi hai, $userName. Aap bol sakte hain: 'yaad rakhna ke ...'"
                    DetectedLang.ENGLISH -> "I don't have any personal memories saved yet, $userName. Try saying \"remember that I run a tech YouTube channel.\""
                }
            } else {
                val summary = existingMemories.take(6).joinToString("\n• ", prefix = "• ") { "${it.key}: ${it.value}" }
                when (lang) {
                    DetectedLang.URDU -> "مجھے آپ کے بارے میں یہ باتیں یاد ہیں:\n$summary"
                    DetectedLang.ROMAN_URDU -> "Mujhe aapke baare mein ye baatein yaad hain, $userName:\n$summary"
                    DetectedLang.ENGLISH -> "Here's what I remember locally about you, $userName:\n$summary"
                }
            }
            return CommandOutcome.Handled(reply, "offline_memory", lang)
        }

        // 6. Create Note
        extractNote(text)?.let { content ->
            val title = content.split(" ").take(4).joinToString(" ").ifBlank { "Quick Note" }
            val reply = when (lang) {
                DetectedLang.URDU -> "میں نے آپ کا نوٹ محفوظ کر دیا ہے: $content"
                DetectedLang.ROMAN_URDU -> "Note save kar diya hai, $userName: \"$content\""
                DetectedLang.ENGLISH -> "Note saved offline: \"$content\""
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang, saveNote = title to content)
        }

        // 7. List Notes
        if (lower.contains("show notes") || lower.contains("read my notes") || lower.contains("mere notes") || lower.contains("notes dikhao") || text.contains("نوٹس دکھاؤ") || text.contains("میرے نوٹس")) {
            val reply = if (existingNotes.isEmpty()) {
                when (lang) {
                    DetectedLang.URDU -> "ابھی کوئی نوٹ محفوظ نہیں ہے۔ آپ کہہ سکتے ہیں: نوٹ لکھو خریداری کرنی ہے۔"
                    DetectedLang.ROMAN_URDU -> "Abhi koi note save nahi hai, $userName. Aap bol sakte hain: \"note likho shopping karni hai\"."
                    DetectedLang.ENGLISH -> "You don't have any saved notes yet, $userName. Say \"note: buy groceries\" to create one."
                }
            } else {
                val list = existingNotes.take(5).joinToString("\n• ", prefix = "• ") { "${it.title}: ${it.content.take(60)}" }
                when (lang) {
                    DetectedLang.URDU -> "آپ کے محفوظ نوٹس یہ ہیں:\n$list"
                    DetectedLang.ROMAN_URDU -> "Aapke saved offline notes ye hain ($userName):\n$list"
                    DetectedLang.ENGLISH -> "Here are your latest offline notes ($userName):\n$list"
                }
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
        }

        // 8. Create Reminder / Task
        extractTaskOrReminder(text)?.let { (taskTitle, isReminder) ->
            val reply = if (isReminder) {
                when (lang) {
                    DetectedLang.URDU -> "ریمائنڈر محفوظ کر دیا گیا ہے: $taskTitle"
                    DetectedLang.ROMAN_URDU -> "Reminder save kar diya hai, $userName: \"$taskTitle\""
                    DetectedLang.ENGLISH -> "Reminder saved to your Tasks list: \"$taskTitle\""
                }
            } else {
                when (lang) {
                    DetectedLang.URDU -> "ٹاسک شامل کر دیا گیا ہے: $taskTitle"
                    DetectedLang.ROMAN_URDU -> "Task add kar diya hai, $userName: \"$taskTitle\""
                    DetectedLang.ENGLISH -> "Task added offline: \"$taskTitle\""
                }
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang, saveTask = taskTitle to isReminder)
        }

        // 9. List Tasks
        if (lower.contains("my tasks") || lower.contains("show tasks") || lower.contains("mere task") || lower.contains("my reminders") || text.contains("میرے کام") || text.contains("میرے ٹاسک")) {
            val pending = existingTasks.filterNot { it.isCompleted }
            val reply = if (pending.isEmpty()) {
                when (lang) {
                    DetectedLang.URDU -> "شاباش! ابھی آپ کا کوئی باقی کام نہیں ہے، $userName۔"
                    DetectedLang.ROMAN_URDU -> "Sab clear hai! Abhi koi pending task nahi hai, $userName."
                    DetectedLang.ENGLISH -> "All clear! You have no pending tasks right now, $userName."
                }
            } else {
                val list = pending.take(6).joinToString("\n• ", prefix = "• ") { it.title }
                when (lang) {
                    DetectedLang.URDU -> "آپ کے ${pending.size} باقی کام یہ ہیں:\n$list"
                    DetectedLang.ROMAN_URDU -> "Aapke ${pending.size} pending kaam ye hain:\n$list"
                    DetectedLang.ENGLISH -> "You have ${pending.size} pending task(s):\n$list"
                }
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
        }

        // 10. Set Alarm
        if (lower.contains("alarm") || text.contains("الارم")) {
            val parsed = parseAlarmTime(lower)
            val hour = parsed.first
            val minute = parsed.second
            val display = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
            val action = PendingSensitiveAction.SetAlarm(
                hour = hour,
                minute = minute,
                label = "Baby AI Alarm",
                description = when (lang) {
                    DetectedLang.URDU -> "کیا کلاک ایپ کھول کر $display کا الارم لگاؤں؟"
                    DetectedLang.ROMAN_URDU -> "Clock app khol kar $display ka alarm laga doon?"
                    DetectedLang.ENGLISH -> "Open your Clock app to set an alarm for $display?"
                }
            )
            if (confirmSensitive) {
                val preview = when (lang) {
                    DetectedLang.URDU -> "جی $userName، $display کا الارم لگانے کے لیے تصدیق کریں۔"
                    DetectedLang.ROMAN_URDU -> "Ji $userName, $display ka alarm lagane ke liye confirm karein."
                    DetectedLang.ENGLISH -> "Sure $userName — please confirm setting an alarm for $display."
                }
                return CommandOutcome.ConfirmRequired(
                    action = action,
                    previewReply = preview,
                    language = lang
                )
            } else {
                deviceActions.setAlarm(hour, minute, "Baby AI Alarm")
                val msg = when (lang) {
                    DetectedLang.URDU -> "$display کا الارم لگانے کے لیے کلاک ایپ کھول رہی ہوں۔"
                    DetectedLang.ROMAN_URDU -> "$display ka alarm lagane ke liye Clock app khol rahi hoon."
                    DetectedLang.ENGLISH -> "Opening Clock to set alarm for $display."
                }
                return CommandOutcome.Handled(msg, "offline_cmd", lang)
            }
        }

        // 11. Set Timer
        if (lower.contains("timer") || text.contains("ٹائمر")) {
            val seconds = parseTimerSeconds(lower)
            val mins = seconds / 60
            val label = if (mins >= 1) "$mins min" else "$seconds sec"
            val action = PendingSensitiveAction.SetTimer(
                seconds = seconds,
                label = "Baby AI Timer",
                description = when (lang) {
                    DetectedLang.URDU -> "کیا کلاک ایپ میں $label کا ٹائمر شروع کروں؟"
                    DetectedLang.ROMAN_URDU -> "Clock app mein $label ka timer shuru kar doon?"
                    DetectedLang.ENGLISH -> "Start a $label timer in your Clock app?"
                }
            )
            if (confirmSensitive) {
                val preview = when (lang) {
                    DetectedLang.URDU -> "$userName، $label کا ٹائمر شروع کرنے کی تصدیق کریں۔"
                    DetectedLang.ROMAN_URDU -> "$label ka timer shuru karne ke liye confirm karein, $userName."
                    DetectedLang.ENGLISH -> "Please confirm starting a $label timer, $userName."
                }
                return CommandOutcome.ConfirmRequired(
                    action = action,
                    previewReply = preview,
                    language = lang
                )
            } else {
                deviceActions.setTimer(seconds, "Baby AI Timer")
                val msg = when (lang) {
                    DetectedLang.URDU -> "$label کا ٹائمر شروع کرنے کے لیے کلاک ایپ کھول رہی ہوں۔"
                    DetectedLang.ROMAN_URDU -> "$label ka timer shuru karne ke liye Clock app khol rahi hoon."
                    DetectedLang.ENGLISH -> "Opening Clock to start a $label timer."
                }
                return CommandOutcome.Handled(msg, "offline_cmd", lang)
            }
        }

        // 12. Flashlight / Torch
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("roshni") || text.contains("ٹارچ") || text.contains("لائٹ")) {
            val turnOff = lower.contains("off") || lower.contains("band") || text.contains("بند")
            val action = PendingSensitiveAction.ToggleFlashlight(
                enable = !turnOff,
                description = when (lang) {
                    DetectedLang.URDU -> if (turnOff) "کیا فلیش لائٹ بند کر دوں؟" else "کیا فلیش لائٹ آن کر دوں؟"
                    DetectedLang.ROMAN_URDU -> if (turnOff) "Flashlight band kar doon?" else "Flashlight on kar doon?"
                    DetectedLang.ENGLISH -> if (turnOff) "Turn off the device flashlight?" else "Turn on the device flashlight?"
                }
            )
            return if (confirmSensitive) {
                val preview = when (lang) {
                    DetectedLang.URDU -> if (turnOff) "فلیش لائٹ بند کرنے کی تصدیق کریں۔" else "فلیش لائٹ آن کرنے کی تصدیق کریں۔"
                    DetectedLang.ROMAN_URDU -> if (turnOff) "Flashlight band karne ki tasdeeq karein." else "Flashlight on karne ki tasdeeq karein."
                    DetectedLang.ENGLISH -> if (turnOff) "Confirm turning off the flashlight." else "Confirm turning on the flashlight."
                }
                CommandOutcome.ConfirmRequired(
                    action = action,
                    previewReply = preview,
                    language = lang
                )
            } else {
                val res = deviceActions.toggleFlashlight(!turnOff)
                val msg = res.fold(
                    onSuccess = { on ->
                        when (lang) {
                            DetectedLang.URDU -> if (on) "فلیش لائٹ آن کر دی ہے۔" else "فلیش لائٹ بند کر دی ہے۔"
                            DetectedLang.ROMAN_URDU -> if (on) "Flashlight on kar di hai." else "Flashlight band kar di hai."
                            DetectedLang.ENGLISH -> if (on) "Flashlight turned on." else "Flashlight turned off."
                        }
                    },
                    onFailure = {
                        when (lang) {
                            DetectedLang.URDU -> "فلیش لائٹ کنٹرول نہیں ہو سکی: ${it.localizedMessage}"
                            DetectedLang.ROMAN_URDU -> "Flashlight control nahi ho saki: ${it.localizedMessage}"
                            DetectedLang.ENGLISH -> "I couldn't control the flashlight: ${it.localizedMessage}"
                        }
                    }
                )
                CommandOutcome.Handled(msg, "offline_cmd", lang)
            }
        }

        // 13. Volume
        if (lower.contains("volume up") || lower.contains("awaz barhao") || lower.contains("louder") || text.contains("آواز بڑھاؤ")) {
            val reply = when (lang) {
                DetectedLang.URDU -> "آواز بڑھا رہی ہوں۔"
                DetectedLang.ROMAN_URDU -> "Awaz barha rahi hoon."
                DetectedLang.ENGLISH -> "Raising your media volume."
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang, adjustVolumeDirection = 1)
        }
        if (lower.contains("volume down") || lower.contains("awaz kam") || lower.contains("quieter") || text.contains("آواز کم")) {
            val reply = when (lang) {
                DetectedLang.URDU -> "آواز کم کر رہی ہوں۔"
                DetectedLang.ROMAN_URDU -> "Awaz kam kar rahi hoon."
                DetectedLang.ENGLISH -> "Lowering your media volume."
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang, adjustVolumeDirection = -1)
        }

        // 14. Read Notifications
        if (lower.contains("notification") || text.contains("نوٹیفیکیشن")) {
            val reply = when (lang) {
                DetectedLang.URDU -> "لوکل نوٹیفیکیشن چیک کر رہی ہوں (صرف اجازت آن ہونے پر کام کرتا ہے)۔"
                DetectedLang.ROMAN_URDU -> "Local notifications check kar rahi hoon (sirf Notification Access on hone par)."
                DetectedLang.ENGLISH -> "Checking your local notifications (only works if Notification Access is enabled)."
            }
            return CommandOutcome.Handled(
                reply = reply,
                source = "offline_cmd",
                language = lang,
                openNotificationAccess = true
            )
        }

        // 15. Search Local Files (SAF)
        if (lower.contains("find file") || lower.contains("search file") || lower.contains("open file") || lower.contains("file dhundo") || text.contains("فائل")) {
            val reply = when (lang) {
                DetectedLang.URDU -> "فائل منتخب کرنے کے لیے اینڈرائیڈ فائل پکر کھول رہی ہوں۔"
                DetectedLang.ROMAN_URDU -> "Secure file picker khol rahi hoon taake aap file select kar sakein."
                DetectedLang.ENGLISH -> "Opening Android's secure file picker so you can select and inspect a local file without granting broad storage permission."
            }
            return CommandOutcome.Handled(
                reply = reply,
                source = "offline_cmd",
                language = lang,
                triggerFileSearch = true
            )
        }

        // 16. Open Android Settings
        extractSettingsShortcut(lower)?.let { shortcut ->
            val action = PendingSensitiveAction.OpenSettings(
                shortcut = shortcut,
                description = when (lang) {
                    DetectedLang.URDU -> "کیا ${shortcut.label} سیٹنگز کھولوں؟"
                    DetectedLang.ROMAN_URDU -> "${shortcut.label} settings khol doon?"
                    DetectedLang.ENGLISH -> "Open Android ${shortcut.label} settings?"
                }
            )
            return if (confirmSensitive) {
                val preview = when (lang) {
                    DetectedLang.URDU -> "${shortcut.label} سیٹنگز کھولنے کی تصدیق کریں۔"
                    DetectedLang.ROMAN_URDU -> "${shortcut.label} settings kholne ke liye confirm karein."
                    DetectedLang.ENGLISH -> "Please confirm opening ${shortcut.label} settings."
                }
                CommandOutcome.ConfirmRequired(
                    action = action,
                    previewReply = preview,
                    language = lang
                )
            } else {
                deviceActions.openSettings(shortcut)
                val msg = when (lang) {
                    DetectedLang.URDU -> "${shortcut.label} سیٹنگز کھول رہی ہوں۔"
                    DetectedLang.ROMAN_URDU -> "${shortcut.label} settings khol rahi hoon."
                    DetectedLang.ENGLISH -> "Opening ${shortcut.label} settings."
                }
                CommandOutcome.Handled(msg, "offline_cmd", lang)
            }
        }

        // 17. Open Installed Apps
        extractAppName(text)?.let { target ->
            val app = deviceActions.findAppByQuery(target)
            if (app != null) {
                val action = PendingSensitiveAction.LaunchApp(
                    app = app,
                    description = when (lang) {
                        DetectedLang.URDU -> "کیا ${app.label} ایپ کھولوں؟"
                        DetectedLang.ROMAN_URDU -> "${app.label} app khol doon?"
                        DetectedLang.ENGLISH -> "Open ${app.label} on your device?"
                    }
                )
                return if (confirmSensitive) {
                    val preview = when (lang) {
                        DetectedLang.URDU -> "${app.label} مل گئی ہے۔ کھولنے کے لیے تصدیق کریں۔"
                        DetectedLang.ROMAN_URDU -> "${app.label} mil gayi hai. Kholne ke liye confirm karein."
                        DetectedLang.ENGLISH -> "Found ${app.label}. Please confirm to open it."
                    }
                    CommandOutcome.ConfirmRequired(
                        action = action,
                        previewReply = preview,
                        language = lang
                    )
                } else {
                    deviceActions.launchApp(app.packageName)
                    val msg = when (lang) {
                        DetectedLang.URDU -> "${app.label} کھول رہی ہوں۔"
                        DetectedLang.ROMAN_URDU -> "${app.label} khol rahi hoon."
                        DetectedLang.ENGLISH -> "Opening ${app.label}."
                    }
                    CommandOutcome.Handled(msg, "offline_cmd", lang)
                }
            }
        }

        // 18. Friendly thank-you
        if (lower in listOf("thanks", "thank you", "shukriya", "bohat shukriya", "jazakallah") || text.contains("شکریہ")) {
            val reply = when (lang) {
                DetectedLang.URDU -> "کوئی بات نہیں $userName! میں ہمیشہ حاضر ہوں۔"
                DetectedLang.ROMAN_URDU -> "Koi baat nahi $userName! Jab chahein bula lein."
                DetectedLang.ENGLISH -> "You're always welcome, $userName! Happy to help."
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
        }

        // Otherwise, pass to AI Brain (Online Firebase AI Logic if enabled & connected, else honest offline explanation)
        return CommandOutcome.PassToAiBrain(
            language = lang,
            effectivePrompt = text,
            forceWebSearch = shouldUseLiveWebSearch(text)
        )
    }

    private fun extractLanguageSwitch(lower: String, raw: String): LanguageMode? {
        val asksToTalk = lower.contains("baat karo") || lower.contains("speak in") ||
            lower.contains("talk in") || lower.contains("reply in") ||
            lower.contains("jawab do") || raw.contains("بات کرو") || raw.contains("جواب دو")
        if (!asksToTalk) return null
        return when {
            lower.contains("roman urdu") || lower.contains("رومن اردو") -> LanguageMode.ROMAN_URDU
            lower.contains("urdu") || raw.contains("اردو") -> LanguageMode.URDU
            lower.contains("english") || raw.contains("انگلش") || raw.contains("انگریزی") -> LanguageMode.ENGLISH
            else -> null
        }
    }

    private fun extractWebSearchQuery(text: String): String? {
        val trimmed = text.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("search note") ||
            lower.startsWith("search file") ||
            lower.startsWith("search task") ||
            lower.startsWith("search memor")
        ) {
            return null
        }
        val patterns = listOf(
            Regex("(?i)^(?:internet par|internet pe|google par|google pe|online)\\s+(?:search karo|dhundo|talash karo|search)\\s*(.*)$"),
            Regex("(?i)^search(?:\\s+(?:online|google|the web|internet))?\\s+(?:for\\s+)?(.+)$"),
            Regex("^(?:انٹرنیٹ پر|گوگل پر|آن لائن)\\s+(?:سرچ کرو|تلاش کرو|ڈھونڈو)\\s*(.*)$")
        )
        for (p in patterns) {
            val match = p.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
            if (!match.isNullOrBlank()) return match
        }
        return null
    }

    private fun matchesCodingOrAppBuilderQuery(lower: String, raw: String): Boolean {
        return lower.contains("android app banao") || lower.contains("website banao") ||
            lower.contains("app banao") || lower.contains("build an app") ||
            lower.contains("create an app") || lower.contains("coding error") ||
            lower.contains("fix this error") || lower.contains("debug") ||
            raw.contains("ایپ بناؤ") || raw.contains("ویب سائٹ بناؤ") ||
            raw.contains("کوڈنگ") || raw.contains("ایرر ٹھیک")
    }

    private fun matchesOpenCalculator(lower: String, raw: String): Boolean {
        return lower == "calculator" || lower == "open calculator" ||
            lower.contains("calculator kholo") || lower.contains("calculator open") ||
            raw.contains("کیلکولیٹر کھولو")
    }

    private fun matchesCreatorQuery(lower: String, raw: String): Boolean {
        return lower.contains("who created you") ||
            lower.contains("who made you") ||
            lower.contains("who built you") ||
            lower.contains("who is your creator") ||
            lower.contains("who developed you") ||
            lower.contains("kisne banaya") ||
            lower.contains("kis ne banaya") ||
            lower.contains("banane wala") ||
            raw.contains("کس نے بنایا") ||
            raw.contains("خالق")
    }

    private fun matchesGreeting(lower: String): Boolean {
        val exact = setOf(
            "hi", "hello", "hey", "hey baby", "baby", "salam", "assalam o alaikum",
            "assalam-o-alaikum", "assalamualaikum", "aoa", "good morning", "good evening",
            "good afternoon", "salam baby", "hello baby", "hey baby ai",
            "السلام علیکم", "اسلام علیکم", "السلام و علیکم", "سلام", "ہیلو", "ہیلو بے بی",
            "السلام علیکم بے بی"
        )
        return lower in exact
    }

    private fun matchesTimeQuery(lower: String, raw: String): Boolean {
        if (lower.contains("alarm") || raw.contains("الارم") ||
            lower.contains("timer") || raw.contains("ٹائمر") ||
            lower.contains("remind") || raw.contains("یاد دلا")
        ) {
            return false
        }
        return lower.contains("what time") || lower.contains("current time") ||
            lower.contains("time kya") || lower.contains("waqt kya") ||
            lower.contains("kitne baje") || lower == "time" ||
            raw.contains("کیا وقت") || raw.contains("کتنے بجے") ||
            raw.contains("وقت کیا") || raw.contains("ابھی وقت")
    }

    private fun matchesDateQuery(lower: String, raw: String): Boolean {
        return lower.contains("what date") || lower.contains("today's date") ||
            lower.contains("what day is") || lower.contains("aaj ki tareekh") ||
            lower.contains("aaj kya din") || lower == "date" ||
            raw.contains("تاریخ")
    }

    private fun extractMemory(text: String): Pair<String, String>? {
        val patterns = listOf(
            Regex("(?i)^remember that\\s+(.+)"),
            Regex("(?i)^remember:\\s*(.+)"),
            Regex("(?i)^yaad rakhna(?: ke)?\\s+(.+)"),
            Regex("^یاد رکھنا(?: کہ)?\\s+(.+)")
        )
        for (p in patterns) {
            val value = p.find(text)?.groupValues?.get(1)?.trim()
            if (!value.isNullOrBlank()) {
                val key = value.split(" ").take(3).joinToString(" ").replaceFirstChar { it.uppercase() }
                return key to value
            }
        }
        return null
    }

    private fun extractNote(text: String): String? {
        val patterns = listOf(
            Regex("(?i)^(?:create|save|add|take|make)(?: a)? note:?\\s+(.+)"),
            Regex("(?i)^note:?\\s+(.+)"),
            Regex("(?i)^note likho:?\\s+(.+)"),
            Regex("^(?:نوٹ لکھو|نوٹ محفوظ کرو):?\\s+(.+)")
        )
        for (p in patterns) {
            val match = p.find(text)?.groupValues?.get(1)?.trim()
            if (!match.isNullOrBlank()) return match
        }
        return null
    }

    private fun extractTaskOrReminder(text: String): Pair<String, Boolean>? {
        val reminderPatterns = listOf(
            Regex("(?i)^remind me to\\s+(.+)"),
            Regex("(?i)^(?:mujhe\\s+)?reminder\\s+(?:do|laga do|set karo):?\\s*(.+)"),
            Regex("(?i)^reminder:?\\s+(.+)"),
            Regex("(?i)^(?:mujhe\\s+)?yaad dilao(?: ke)?\\s+(.+)"),
            Regex("^(?:مجھے\\s+)?یاد دلاؤ(?: کہ)?\\s+(.+)"),
            Regex("^(?:مجھے\\s+)?ریمائنڈر\\s+(?:دو|لگا دو|سیٹ کرو):?\\s*(.+)")
        )
        for (p in reminderPatterns) {
            val match = p.find(text)?.groupValues?.get(1)?.trim()
            if (!match.isNullOrBlank()) return match to true
        }
        val taskPatterns = listOf(
            Regex("(?i)^(?:add|create) task:?\\s+(.+)"),
            Regex("(?i)^task:?\\s+(.+)"),
            Regex("(?i)^task add karo:?\\s+(.+)")
        )
        for (p in taskPatterns) {
            val match = p.find(text)?.groupValues?.get(1)?.trim()
            if (!match.isNullOrBlank()) return match to false
        }
        return null
    }

    private fun parseAlarmTime(lower: String): Pair<Int, Int> {
        val regex = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?")
        val match = regex.find(lower)
        if (match != null) {
            var hour = match.groupValues[1].toIntOrNull() ?: 7
            val minute = match.groupValues[2].toIntOrNull() ?: 0
            val amPm = match.groupValues[3]
            val isPmHint = lower.contains("شام") || lower.contains("رات") || lower.contains("shaam") || lower.contains("raat")
            val isAmHint = lower.contains("صبح") || lower.contains("subah")
            if ((amPm == "pm" || (amPm.isBlank() && isPmHint)) && hour in 1..11) hour += 12
            if ((amPm == "am" || (amPm.isBlank() && isAmHint)) && hour == 12) hour = 0
            return hour.coerceIn(0, 23) to minute.coerceIn(0, 59)
        }
        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
        return cal.get(Calendar.HOUR_OF_DAY) to 0
    }

    private fun parseTimerSeconds(lower: String): Int {
        val secMatch = Regex("(\\d+)\\s*(?:sec|second|seconds)").find(lower)
        if (secMatch != null) return (secMatch.groupValues[1].toIntOrNull() ?: 60).coerceAtLeast(1)
        val minMatch = Regex("(\\d+)\\s*(?:min|minute|minutes)").find(lower)
        if (minMatch != null) return (minMatch.groupValues[1].toIntOrNull() ?: 5) * 60
        return 300
    }

    private fun extractSettingsShortcut(lower: String): SettingsShortcut? {
        if (!lower.contains("setting") && !lower.contains("wi-fi") && !lower.contains("wifi") && !lower.contains("bluetooth")) {
            return null
        }
        return when {
            lower.contains("wifi") || lower.contains("wi-fi") -> SettingsShortcut.WIFI
            lower.contains("bluetooth") -> SettingsShortcut.BLUETOOTH
            lower.contains("sound") || lower.contains("audio") -> SettingsShortcut.SOUND
            lower.contains("display") || lower.contains("brightness") -> SettingsShortcut.DISPLAY
            lower.contains("battery") -> SettingsShortcut.BATTERY
            lower.contains("tts") || lower.contains("voice setting") -> SettingsShortcut.TTS
            lower.contains("notification") -> SettingsShortcut.NOTIFICATIONS
            lower.contains("setting") -> SettingsShortcut.GENERAL
            else -> null
        }
    }

    private fun extractAppName(text: String): String? {
        val patterns = listOf(
            Regex("(?i)^open\\s+(?:the\\s+)?(.+?)(?:\\s+app)?$"),
            Regex("(?i)^launch\\s+(.+)$"),
            Regex("(?i)^(.+?)\\s+kholo$"),
            Regex("(?i)^(.+?)\\s+open karo$")
        )
        for (p in patterns) {
            val match = p.find(text.trim())?.groupValues?.get(1)?.trim()
            if (!match.isNullOrBlank()) return match
        }
        return null
    }
}
