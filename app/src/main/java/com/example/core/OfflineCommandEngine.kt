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
        val adjustVolumeDirection: Int? = null
    ) : CommandOutcome

    data class ConfirmRequired(
        val action: PendingSensitiveAction,
        val previewReply: String,
        val language: DetectedLang
    ) : CommandOutcome

    data class PassToAiBrain(
        val language: DetectedLang
    ) : CommandOutcome
}

class OfflineCommandEngine(
    private val deviceActions: DeviceActionsHelper
) {
    private val romanUrduHints = listOf(
        "kya", "hai", "hain", "karo", "kholo", "batao", "mera", "mere", "meri", "yaad",
        "likho", "waqt", "tareekh", "aaj", "subah", "shaam", "raat", "shukriya", "theek",
        "madad", "kaise", "kaisi", "naam", "kitna", "kitne", "salam", "assalam", "walaikum",
        "bhai", "dost", "chalo", "band", "awaz", "roshni", "dhundo", "mujhe", "hum"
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
        val text = rawInput.trim()
        val lower = text.lowercase()
        val lang = detectLanguage(text, languageMode)

        // 1. Greeting & Self-introduction
        if (matchesGreeting(lower)) {
            val reply = when (lang) {
                DetectedLang.URDU ->
                    "وعلیکم السلام $userName! میں بے بی اے آئی ہوں، آپ کی ذاتی اسمارٹ اسسٹنٹ۔ بتائیں، آج آپ کی کیا مدد کروں؟"
                DetectedLang.ROMAN_URDU ->
                    "Assalam-o-Alaikum $userName! Main Baby AI hoon, aapki personal assistant. Boliye, aaj kya kaam karna hai?"
                DetectedLang.ENGLISH ->
                    "Hello $userName! I'm Baby AI, your personal assistant. How can I help you today?"
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
        }

        // 1b. Creator Attribution (Exact required response)
        if (matchesCreatorQuery(lower, text)) {
            return CommandOutcome.Handled("Mujhe Rehman ne banaya hai.", "offline_cmd", lang)
        }

        if (lower.contains("who are you") || lower.contains("your name") || lower.contains("tum kaun ho") || lower.contains("apna naam") || text.contains("تم کون ہو")) {
            val reply = when (lang) {
                DetectedLang.URDU ->
                    "میرا نام بے بی اے آئی ہے۔ میں $userName کی آف لائن فرسٹ ذاتی اسسٹنٹ ہوں اور اردو، رومن اردو اور انگلش سمجھ سکتی ہوں۔"
                DetectedLang.ROMAN_URDU ->
                    "Mera naam Baby AI hai! Main $userName ki offline-first personal assistant hoon — Urdu, Roman Urdu aur English mein aapki madad ke liye tayar hoon."
                DetectedLang.ENGLISH ->
                    "I'm Baby AI, $userName's privacy-first personal smart assistant. I work offline for commands, voice, notes, reminders, and calculations — and can connect to online AI when you allow it."
            }
            return CommandOutcome.Handled(reply, "offline_cmd", lang)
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
        if (lower.contains("show notes") || lower.contains("read my notes") || lower.contains("mere notes") || lower.contains("notes dikhao")) {
            val reply = if (existingNotes.isEmpty()) {
                "You don't have any saved notes yet, $userName. Say \"note: buy groceries\" to create one."
            } else {
                val list = existingNotes.take(5).joinToString("\n• ", prefix = "• ") { "${it.title}: ${it.content.take(60)}" }
                "Here are your latest offline notes ($userName):\n$list"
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
        if (lower.contains("my tasks") || lower.contains("show tasks") || lower.contains("mere task") || lower.contains("my reminders")) {
            val pending = existingTasks.filterNot { it.isCompleted }
            val reply = if (pending.isEmpty()) {
                "All clear! You have no pending tasks right now, $userName."
            } else {
                val list = pending.take(6).joinToString("\n• ", prefix = "• ") { it.title }
                "You have ${pending.size} pending task(s):\n$list"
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
                description = "Open your Clock app to set an alarm for $display?"
            )
            if (confirmSensitive) {
                return CommandOutcome.ConfirmRequired(
                    action = action,
                    previewReply = "Sure $userName — please confirm setting an alarm for $display.",
                    language = lang
                )
            } else {
                deviceActions.setAlarm(hour, minute, "Baby AI Alarm")
                return CommandOutcome.Handled("Opening Clock to set alarm for $display.", "offline_cmd", lang)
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
                description = "Start a $label timer in your Clock app?"
            )
            if (confirmSensitive) {
                return CommandOutcome.ConfirmRequired(
                    action = action,
                    previewReply = "Please confirm starting a $label timer, $userName.",
                    language = lang
                )
            } else {
                deviceActions.setTimer(seconds, "Baby AI Timer")
                return CommandOutcome.Handled("Opening Clock to start a $label timer.", "offline_cmd", lang)
            }
        }

        // 12. Flashlight / Torch
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("roshni") || text.contains("ٹارچ")) {
            val turnOff = lower.contains("off") || lower.contains("band") || text.contains("بند")
            val action = PendingSensitiveAction.ToggleFlashlight(
                enable = !turnOff,
                description = if (turnOff) "Turn off the device flashlight?" else "Turn on the device flashlight?"
            )
            return if (confirmSensitive) {
                CommandOutcome.ConfirmRequired(
                    action = action,
                    previewReply = if (turnOff) "Confirm turning off the flashlight." else "Confirm turning on the flashlight.",
                    language = lang
                )
            } else {
                val res = deviceActions.toggleFlashlight(!turnOff)
                val msg = res.fold(
                    onSuccess = { on -> if (on) "Flashlight turned on." else "Flashlight turned off." },
                    onFailure = { "I couldn't control the flashlight: ${it.localizedMessage}" }
                )
                CommandOutcome.Handled(msg, "offline_cmd", lang)
            }
        }

        // 13. Volume
        if (lower.contains("volume up") || lower.contains("awaz barhao") || lower.contains("louder")) {
            return CommandOutcome.Handled("Raising your media volume.", "offline_cmd", lang, adjustVolumeDirection = 1)
        }
        if (lower.contains("volume down") || lower.contains("awaz kam") || lower.contains("quieter")) {
            return CommandOutcome.Handled("Lowering your media volume.", "offline_cmd", lang, adjustVolumeDirection = -1)
        }

        // 14. Read Notifications
        if (lower.contains("notification") || text.contains("نوٹیفیکیشن")) {
            return CommandOutcome.Handled(
                reply = "Checking your local notifications (only works if Notification Access is enabled).",
                source = "offline_cmd",
                language = lang,
                openNotificationAccess = true
            )
        }

        // 15. Search Local Files (SAF)
        if (lower.contains("find file") || lower.contains("search file") || lower.contains("open file") || lower.contains("file dhundo") || text.contains("فائل")) {
            return CommandOutcome.Handled(
                reply = "Opening Android's secure file picker so you can select and inspect a local file without granting broad storage permission.",
                source = "offline_cmd",
                language = lang,
                triggerFileSearch = true
            )
        }

        // 16. Open Android Settings
        extractSettingsShortcut(lower)?.let { shortcut ->
            val action = PendingSensitiveAction.OpenSettings(
                shortcut = shortcut,
                description = "Open Android ${shortcut.label} settings?"
            )
            return if (confirmSensitive) {
                CommandOutcome.ConfirmRequired(
                    action = action,
                    previewReply = "Please confirm opening ${shortcut.label} settings.",
                    language = lang
                )
            } else {
                deviceActions.openSettings(shortcut)
                CommandOutcome.Handled("Opening ${shortcut.label} settings.", "offline_cmd", lang)
            }
        }

        // 17. Open Installed Apps
        extractAppName(text)?.let { target ->
            val app = deviceActions.findAppByQuery(target)
            if (app != null) {
                val action = PendingSensitiveAction.LaunchApp(
                    app = app,
                    description = "Open ${app.label} on your device?"
                )
                return if (confirmSensitive) {
                    CommandOutcome.ConfirmRequired(
                        action = action,
                        previewReply = "Found ${app.label}. Please confirm to open it.",
                        language = lang
                    )
                } else {
                    deviceActions.launchApp(app.packageName)
                    CommandOutcome.Handled("Opening ${app.label}.", "offline_cmd", lang)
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
        return CommandOutcome.PassToAiBrain(lang)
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
            "assalamualaikum", "aoa", "good morning", "good evening", "good afternoon"
        )
        return lower in exact || lower == "السلام علیکم" || lower == "ہیلو"
    }

    private fun matchesTimeQuery(lower: String, raw: String): Boolean {
        return lower.contains("what time") || lower.contains("current time") ||
            lower.contains("time kya") || lower.contains("waqt kya") ||
            lower.contains("kitne baje") || lower == "time" ||
            raw.contains("وقت") || raw.contains("بجے")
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
            Regex("(?i)^reminder:?\\s+(.+)"),
            Regex("(?i)^yaad dilao(?: ke)?\\s+(.+)"),
            Regex("^یاد دلاؤ(?: کہ)?\\s+(.+)")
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
            if (amPm == "pm" && hour in 1..11) hour += 12
            if (amPm == "am" && hour == 12) hour = 0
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
