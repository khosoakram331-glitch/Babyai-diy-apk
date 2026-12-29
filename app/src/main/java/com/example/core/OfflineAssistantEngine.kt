package com.example.core

import com.example.data.local.MemoryFactEntity
import com.example.data.local.NoteEntity
import com.example.data.local.TaskReminderEntity
import java.util.Locale

object OfflineAssistantEngine {

    private data class UnitConversion(
        val regex: Regex,
        val convert: (Double) -> Pair<String, String>
    )

    private val conversions = listOf(
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:km|kilometer|kilometers)\\s*(?:to|in|mein)\\s*(?:miles?|mi)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f km", v) to String.format(Locale.US, "%.2f miles", v * 0.621371)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:miles?|mi)\\s*(?:to|in|mein)\\s*(?:km|kilometers?)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f miles", v) to String.format(Locale.US, "%.2f km", v * 1.60934)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:kg|kilo|kilograms?)\\s*(?:to|in|mein)\\s*(?:lb|lbs|pounds?)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f kg", v) to String.format(Locale.US, "%.2f lbs", v * 2.20462)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:lb|lbs|pounds?)\\s*(?:to|in|mein)\\s*(?:kg|kilograms?)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f lbs", v) to String.format(Locale.US, "%.2f kg", v * 0.453592)
        },
        UnitConversion(Regex("(-?\\d+(?:\\.\\d+)?)\\s*(?:°?c|celsius)\\s*(?:to|in|mein)\\s*(?:°?f|fahrenheit)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.1f°C", v) to String.format(Locale.US, "%.1f°F", v * 9.0 / 5.0 + 32.0)
        },
        UnitConversion(Regex("(-?\\d+(?:\\.\\d+)?)\\s*(?:°?f|fahrenheit)\\s*(?:to|in|mein)\\s*(?:°?c|celsius)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.1f°F", v) to String.format(Locale.US, "%.1f°C", (v - 32.0) * 5.0 / 9.0)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:gb|gigabytes?)\\s*(?:to|in|mein)\\s*(?:mb|megabytes?)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f GB", v) to String.format(Locale.US, "%.0f MB", v * 1024.0)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:mb|megabytes?)\\s*(?:to|in|mein)\\s*(?:gb|gigabytes?)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.0f MB", v) to String.format(Locale.US, "%.3f GB", v / 1024.0)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:hours?|hrs?)\\s*(?:to|in|mein)\\s*(?:min|minutes?)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f hours", v) to String.format(Locale.US, "%.0f minutes", v * 60.0)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:min|minutes?)\\s*(?:to|in|mein)\\s*(?:sec|seconds?)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f min", v) to String.format(Locale.US, "%.0f seconds", v * 60.0)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:feet|ft)\\s*(?:to|in|mein)\\s*(?:cm|centimeters?)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f ft", v) to String.format(Locale.US, "%.1f cm", v * 30.48)
        },
        UnitConversion(Regex("(\\d+(?:\\.\\d+)?)\\s*(?:m|meter|meters?)\\s*(?:to|in|mein)\\s*(?:feet|ft)", RegexOption.IGNORE_CASE)) { v ->
            String.format(Locale.US, "%.2f m", v) to String.format(Locale.US, "%.2f ft", v * 3.28084)
        }
    )

    fun answerOffline(
        prompt: String,
        userName: String,
        lang: DetectedLang,
        memories: List<MemoryFactEntity>,
        notes: List<NoteEntity>,
        tasks: List<TaskReminderEntity>
    ): String {
        val text = prompt.trim()
        val lower = text.lowercase(Locale.ROOT)

        // 1. Unit Conversions
        tryUnitConversion(text, lang)?.let { return it }

        // 2. Local Memory / Notes / Tasks Smart Search
        searchLocalData(lower, userName, lang, memories, notes, tasks)?.let { return it }

        // 3. YouTube Content Ideas & Scripts
        if (lower.containsAny("youtube", "thumbnail", "channel", "subscriber", "shorts", "vlog", "hook")) {
            return buildYouTubePack(text, userName, lang)
        }

        // 4. Video Editing Ideas & Workflow
        if (lower.containsAny("video edit", "editing", "capcut", "premiere", "transition", "b-roll", "broll", "reels", "color grad", "lufs")) {
            return buildVideoEditingGuide(text, userName, lang)
        }

        // 5. AI Prompt Writer
        if (lower.containsAny("prompt", "midjourney", "image prompt", "ai art")) {
            return buildPromptTemplates(text, userName, lang)
        }

        // 6. Code Generator / Offline Blueprints (checked before story/script so "python script" returns code!)
        if (lower.containsAny("code", "kotlin", "compose", "python", "html", "javascript", "button", "room", "viewmodel", "android studio", "کوڈ")) {
            return buildCodeBlueprint(text, lower)
        }

        // 7. Stories & Short Scripts
        if (lower.containsAny("story", "script", "kahani", "dialogue", "motivational", "inspiring", "کہانی", "اسکرپٹ")) {
            return buildStoryScript(text, userName, lang)
        }

        // 8. Android Troubleshooting Playbooks
        if (lower.containsAny("battery", "drain", "lag", "slow", "hang", "crash", "overheat", "heat", "storage", "full", "wifi", "bluetooth", "mic", "microphone", "urdu voice", "tts", "troubleshoot")) {
            return buildAndroidTroubleshoot(lower, userName, lang)
        }

        // 9. Educational Knowledge Base
        buildEducationalAnswer(lower, lang)?.let { return it }

        // 10. Helpful Offline Assistant Summary & Structured Guidance (Honest, no fake cloud claims!)
        return when (lang) {
            DetectedLang.URDU -> """
                جی $userName، میں ابھی 100% آف لائن موڈ میں ہوں اور انٹرنیٹ استعمال نہیں کر رہی۔
                
                آپ کے سوال "$text" کے لیے میں یہ آف لائن کام فوراً کر سکتی ہوں:
                • YouTube اسکرپٹ، ہکس اور تھمب نیل آئیڈیاز
                • ویڈیو ایڈیٹنگ ورک فلو اور پرامپٹ رائٹنگ
                • کوٹلن/پائیتھون کوڈ بلیو پرنٹس اور اینڈرائیڈ ٹربل شوٹنگ
                • کیلکولیٹر، یونٹ کنورژن (km/miles, kg/lbs, C/F, GB/MB)
                • نوٹس، ٹاسکس، ریمائنڈر، الارم، ایپس اور سیٹنگز
                
                نوٹ: مکمل اوپن اینڈڈ LLM جوابات کے لیے یا تو سیٹنگز میں لوکل GGUF ماڈل رن ٹائم درکار ہے یا ضرورت پر Online AI آن کر سکتے ہیں۔
            """.trimIndent()
            DetectedLang.ROMAN_URDU -> """
                Ji $userName, main abhi 100% offline mode mein hoon (bina internet ke).
                
                "$text" ke liye aap ye offline tools try karein:
                • YouTube Ideas / Hooks: likhein "youtube ideas for <topic>"
                • Video Editing Plan: likhein "video editing tips for <topic>"
                • Prompt Writer: likhein "write prompt for <topic>"
                • Short Script / Story: likhein "write script about <topic>"
                • Code Snippets: likhein "kotlin compose button code" ya "python code"
                • Android Fix: likhein "battery drain", "phone lag", ya "storage full"
                • Quick Utilities: math, km to miles, kg to lb, notes, reminders, alarms, apps & settings!
            """.trimIndent()
            DetectedLang.ENGLISH -> """
                I'm working 100% offline right now, $userName. While I don't have a bundled local LLM for arbitrary essays, my built-in Offline Brain handles:
                • YouTube hooks, titles & outlines — try "youtube ideas for <topic>"
                • Video editing workflows — try "video editing plan for <topic>"
                • Prompt blueprints — try "write prompts for <topic>"
                • 60-second stories & scripts — try "write script about <topic>"
                • Code templates — try "kotlin compose button code" or "python script"
                • Android troubleshooting — try "battery drain", "phone lag", or "offline urdu voice"
                • Unit conversion (km to miles, kg to lb, C to F, GB to MB), math, notes, reminders, alarms, apps & settings.
            """.trimIndent()
        }
    }

    private fun tryUnitConversion(text: String, lang: DetectedLang): String? {
        for (item in conversions) {
            val match = item.regex.find(text) ?: continue
            val value = match.groupValues[1].toDoubleOrNull() ?: continue
            val (fromStr, toStr) = item.convert(value)
            return when (lang) {
                DetectedLang.URDU -> "$fromStr برابر ہے $toStr کے۔"
                DetectedLang.ROMAN_URDU -> "$fromStr barabar hai $toStr ke."
                DetectedLang.ENGLISH -> "$fromStr equals $toStr."
            }
        }
        return null
    }

    private fun searchLocalData(
        lower: String,
        userName: String,
        lang: DetectedLang,
        memories: List<MemoryFactEntity>,
        notes: List<NoteEntity>,
        tasks: List<TaskReminderEntity>
    ): String? {
        if (!lower.containsAny("search note", "find note", "search task", "my note", "find memory")) {
            return null
        }
        val query = lower
            .replace(Regex("(search note|find note|search task|my note|find memory|for|about|in|:)"), "")
            .trim()
        if (query.isBlank()) return null

        val matchedNotes = notes.filter {
            it.title.lowercase(Locale.ROOT).contains(query) || it.content.lowercase(Locale.ROOT).contains(query)
        }
        val matchedTasks = tasks.filter { it.title.lowercase(Locale.ROOT).contains(query) }
        val matchedMems = memories.filter {
            it.key.lowercase(Locale.ROOT).contains(query) || it.value.lowercase(Locale.ROOT).contains(query)
        }

        if (matchedNotes.isEmpty() && matchedTasks.isEmpty() && matchedMems.isEmpty()) {
            return when (lang) {
                DetectedLang.URDU -> "آف لائن ڈیٹا میں \"$query\" سے متعلق کچھ نہیں ملا۔"
                DetectedLang.ROMAN_URDU -> "$userName, offline notes/tasks mein \"$query\" se kuch nahi mila."
                DetectedLang.ENGLISH -> "I searched your local notes, tasks, and memory offline and found no matches for \"$query\"."
            }
        }

        return buildString {
            appendLine("Offline matches for \"$query\":")
            matchedNotes.take(4).forEach { appendLine("• Note — ${it.title}: ${it.content.take(70)}") }
            matchedTasks.take(4).forEach { appendLine("• Task — ${it.title}${if (it.isCompleted) " (done)" else ""}") }
            matchedMems.take(4).forEach { appendLine("• Memory — ${it.key}: ${it.value}") }
        }.trim()
    }

    private fun extractTopic(raw: String, stripWords: List<String>): String {
        var cleaned = raw
        for (w in stripWords) {
            cleaned = cleaned.replace(Regex("(?i)\\b$w\\b"), " ")
        }
        cleaned = cleaned.replace(Regex("[?:.,]+"), " ").replace(Regex("\\s+"), " ").trim()
        return if (cleaned.length >= 3) cleaned else "Tech & Creator Tips"
    }

    private fun buildYouTubePack(raw: String, userName: String, lang: DetectedLang): String {
        val topic = extractTopic(
            raw,
            listOf("give", "me", "youtube", "video", "ideas", "and", "strong", "opening", "hooks", "for", "titles", "script", "a", "channel", "in", "pakistan", "5", "viral")
        )
        return when (lang) {
            DetectedLang.ROMAN_URDU -> """
                YouTube Offline Content Pack ($userName) — Topic: $topic
                
                5 Video Ideas & Titles:
                1. "$topic: Wo 5 Galtiyan Jo Har Koi Karta Hai!"
                2. "Zero Se Pro: $topic Full Beginner Guide (Urdu)"
                3. "Main Ne 7 Din $topic Try Kiya — Sach Kya Hai?"
                4. "$topic Secret Tricks Jo Koi Nahi Batata"
                5. "2026 Mein $topic Kaise Shuru Karein (Step-by-Step)"
                
                3 Strong Opening Hooks (Pehle 5 seconds):
                • "Agar aap bhi $topic se pareshan hain, toh ye 60 second aapka time bacha denge!"
                • "90% log $topic mein ye ek mistake karte hain — dekhein sahi tareeqa."
                • "Aaj main aapko $topic ka sabse asaan aur working formula dikhane wala hoon."
                
                Retention Outline:
                • 0:00–0:10 Hook + result preview
                • 0:10–0:45 Quick problem & why it matters
                • 0:45–4:00 3–5 practical steps (pattern interrupt every 12s)
                • 4:00–4:30 Recap + next video CTA
                
                Thumbnail Idea: High-contrast subject + 2–3 bold words ("STOP THIS" / "EASY GUIDE") + glowing arrow.
            """.trimIndent()
            DetectedLang.URDU -> """
                یوٹیوب آف لائن کنٹینٹ پیک — موضوع: $topic
                
                عنوانات کے آئیڈیاز:
                1. "$topic: 5 بڑی غلطیاں جن سے بچیں"
                2. "$topic سیکھنے کی مکمل آسان گائیڈ"
                3. "$topic کی وہ ٹرکس جو ہر کریئیٹر کو جاننی چاہئیں"
                
                پہلے 5 سیکنڈ کا ہک:
                • "اگر آپ $topic میں جلدی رزلٹ چاہتے ہیں تو یہ ویڈیو آخر تک دیکھیں۔"
                
                اسٹرکچر:
                • 0:00 ہک اور رزلٹ کی جھلک
                • 0:15 اصل مسئلہ
                • 0:40 مرحلہ وار عملی نکات
                • آخر میں خلاصہ اور سبسکرائب کال ٹو ایکشن
            """.trimIndent()
            else -> """
                YouTube Offline Content Pack — Topic: $topic
                
                5 High-CTR Title Ideas:
                1. "5 Mistakes Beginners Make With $topic"
                2. "How to Master $topic (Step-by-Step Guide)"
                3. "I Tested $topic for 7 Days — Honest Results"
                4. "The Simplest $topic Setup That Actually Works"
                5. "Stop Guessing: $topic Explained in Minutes"
                
                3 Opening Hooks (first 5 seconds):
                • "Most people get $topic completely wrong — here's the shortcut that works."
                • "In the next few minutes, I'll show you the exact $topic system I use."
                • "Before you spend another hour on $topic, watch this first."
                
                Retention Structure:
                • 0:00–0:10 Hook + promise + visual proof
                • 0:10–0:45 Set up the core problem
                • 0:45–4:30 3–5 actionable steps (switch visuals/B-roll every 8–12s)
                • 4:30–5:00 Quick summary + single clear CTA
                
                Thumbnail Tip: 1 clear emotion/object, strong contrast, max 3 bold words.
            """.trimIndent()
        }
    }

    private fun buildVideoEditingGuide(raw: String, userName: String, lang: DetectedLang): String {
        val topic = extractTopic(raw, listOf("suggest", "video", "editing", "workflow", "ideas", "tips", "for", "a", "high", "retention", "plan"))
        return """
            Offline Video Editing Blueprint ($userName) — $topic
            
            1. Pacing & Cuts:
               • Trim every breath, pause > 0.3s, and filler word ("um", "toh").
               • Change visual energy every 4–7s (Shorts/Reels) or 8–12s (YouTube long-form).
            
            2. Visual Layering:
               • Punch-in zoom (105%–112%) on key emphasis lines.
               • Add clean B-roll, screen recordings, or text callouts whenever mentioning numbers/steps.
               • Keep animated captions high-contrast in the safe center-lower third.
            
            3. Audio Polish:
               • Voiceover: -14 LUFS loudness, light noise reduction & subtle EQ boost (2–4 kHz).
               • Background music: -22 to -26 dB so voice stays crystal clear.
               • Use gentle whoosh/pop SFX on text reveals and transitions.
            
            4. Recommended Export Settings:
               • Shorts/Reels: 1080×1920, 30 or 60 fps, 12–18 Mbps H.264.
               • YouTube HD: 1920×1080 (or 3840×2160), 30/60 fps, 18–40 Mbps, AAC 48 kHz.
        """.trimIndent()
    }

    private fun buildPromptTemplates(raw: String, userName: String, lang: DetectedLang): String {
        val topic = extractTopic(raw, listOf("write", "detailed", "cinematic", "prompts", "prompt", "for", "generating", "an", "ai", "3"))
        return """
            Offline Prompt Blueprints ($userName) — $topic
            
            1. Cinematic Thumbnail / Visual Prompt:
            "Ultra-sharp editorial studio shot of $topic, dramatic purple and electric sapphire rim lighting, shallow depth of field, clean negative space on the left for bold headline text, crisp 3D depth, natural reflections, no text, no watermark, 16:9."
            
            2. Deep Learning / Explainer Prompt:
            "Explain $topic to a motivated beginner in clear step-by-step points. Include one everyday analogy, 3 common mistakes to avoid, and a quick summary checklist at the end."
            
            3. Short-Form Script Prompt:
            "Write a punchy 45-second vertical video script about $topic. Start with an irresistible 1-sentence hook, deliver 3 fast practical takeaways, and finish with a memorable closing line."
        """.trimIndent()
    }

    private fun buildStoryScript(raw: String, userName: String, lang: DetectedLang): String {
        val topic = extractTopic(raw, listOf("write", "a", "short", "inspiring", "60-second", "video", "script", "story", "about", "in", "roman", "urdu"))
        return when (lang) {
            DetectedLang.ROMAN_URDU, DetectedLang.URDU -> """
                60-Second Short Script ($userName) — Topic: $topic
                
                [0:00–0:06 | HOOK]
                "Kabhi laga hai ke $topic mushkil hai aur aap peeche reh rahe hain? Ek baat suno..."
                
                [0:06–0:22 | TENSION]
                "Har bada creator ya engineer ek din zero par tha. Farq sirf itna tha ke unhone roz thoda sa progress kiya, rukay nahi."
                
                [0:22–0:45 | LESSON]
                "Aaj sirf 3 kaam karo:
                1. Chhota target set karo — sirf 30 minutes focus.
                2. Perfection chhoro, pehle complete karo.
                3. Kal se 1% behtar bano."
                
                [0:45–0:58 | CLOSING]
                "$topic aapke liye mumkin hai — bas aaj shuru karo. Milte hain agli video mein!"
            """.trimIndent()
            else -> """
                60-Second Short Script — Topic: $topic
                
                [0:00–0:06 | HOOK]
                "Everyone talks about mastering $topic — almost nobody talks about surviving day one."
                
                [0:06–0:22 | TENSION]
                "Waiting until you feel 'ready' keeps good ideas stuck forever. Progress rewards action, not perfection."
                
                [0:22–0:45 | VALUE]
                "Try this simple three-step reset:
                1. Shrink the goal to 25 focused minutes.
                2. Ship version one — improve version two.
                3. Repeat daily until it becomes a habit."
                
                [0:45–0:58 | CLOSE]
                "Start small with $topic today — your future self will thank you."
            """.trimIndent()
        }
    }

    private fun buildCodeBlueprint(raw: String, lower: String): String {
        return when {
            lower.contains("python") -> """
                Offline Python Starter Snippet:
                ```python
                from pathlib import Path
                
                def list_files_by_ext(folder: str, ext: str = ".mp4"):
                    base = Path(folder)
                    return sorted(p.name for p in base.iterdir() if p.suffix.lower() == ext)
                
                if __name__ == "__main__":
                    for name in list_files_by_ext(".", ".mp4"):
                        print(name)
                ```
                Save as `list_videos.py` and run with `python list_videos.py`.
            """.trimIndent()
            lower.contains("html") || lower.contains("css") || lower.contains("javascript") -> """
                Offline HTML/CSS Card Starter:
                ```html
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1" />
                  <style>
                    body { margin:0; font-family:sans-serif; background:#0b0e21; color:#eef0ff; display:grid; place-items:center; min-height:100vh; }
                    .card { padding:24px; border-radius:20px; background:#191f45; border:1px solid #8b5cf6; max-width:340px; }
                  </style>
                </head>
                <body>
                  <div class="card"><h2>Baby AI Ready</h2><p>Offline HTML template.</p></div>
                </body>
                </html>
                ```
            """.trimIndent()
            lower.contains("room") || lower.contains("dao") -> """
                Offline Room Entity + DAO Blueprint (Kotlin):
                ```kotlin
                @Entity(tableName = "items")
                data class ItemEntity(
                    @PrimaryKey(autoGenerate = true) val id: Long = 0,
                    val title: String,
                    val createdAt: Long = System.currentTimeMillis()
                )
                
                @Dao
                interface ItemDao {
                    @Query("SELECT * FROM items ORDER BY createdAt DESC")
                    fun observeAll(): Flow<List<ItemEntity>>
                
                    @Insert(onConflict = OnConflictStrategy.REPLACE)
                    suspend fun insert(item: ItemEntity)
                }
                ```
            """.trimIndent()
            else -> """
                Offline Kotlin / Jetpack Compose Gradient Button Blueprint:
                ```kotlin
                @Composable
                fun AuroraActionButton(label: String, onClick: () -> Unit) {
                    val haptics = LocalHapticFeedback.current
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .background(
                                brush = Brush.horizontalGradient(
                                    listOf(Color(0xFF8B5CF6), Color(0xFF38BDF8))
                                ),
                                shape = RoundedCornerShape(24.dp)
                            )
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                        )
                    }
                }
                ```
            """.trimIndent()
        }
    }

    private fun buildAndroidTroubleshoot(lower: String, userName: String, lang: DetectedLang): String {
        return when {
            lower.containsAny("battery", "drain", "overheat", "heat") -> """
                Offline Android Battery Drain Checklist ($userName):
                1. Settings → Battery → Battery usage: check top 3 draining apps and restrict background usage.
                2. Turn off Wi-Fi/Bluetooth scanning & Always-On Display when not needed.
                3. Enable Dark Mode (saves OLED power) and Adaptive Brightness.
                4. Disable background auto-sync for unused social apps.
                5. Restart phone once a week to clear stuck wakelocks.
                6. If overheating: remove thick case while charging, avoid gaming on charger, and update heavy apps.
            """.trimIndent()
            lower.containsAny("storage", "full") -> """
                Offline Android Storage Cleanup:
                1. Open Files → Clean junk, duplicate downloads, and large WhatsApp/Telegram videos.
                2. Settings → Apps → sort by Size → clear cache of YouTube, Chrome, Instagram, and CapCut.
                3. Remove unused offline maps or old downloaded APK files.
                4. Keep at least 15% free storage so Android stays fast and smooth.
            """.trimIndent()
            lower.containsAny("mic", "microphone", "urdu voice", "tts", "voice") -> """
                Offline Urdu Voice & Mic Troubleshooting:
                1. Settings → Apps → Baby AI → Permissions → ensure Microphone is Allowed.
                2. Inside Baby AI Settings, tap "Download Offline Urdu / English Voice Pack".
                3. In Android Settings → System → Languages → Speech Services, download Urdu (Pakistan) / English offline packs.
                4. If SpeechRecognizer says busy, wait 2 seconds or restart the app.
            """.trimIndent()
            lower.containsAny("lag", "slow", "hang", "crash") -> """
                Offline Android Speed & Crash Fix:
                1. Close heavy background apps and restart the device.
                2. Keep > 15% free internal storage (full storage slows flash memory dramatically).
                3. Clear cache for the crashing app: Settings → Apps → [App] → Storage → Clear Cache.
                4. Check for Android System WebView & OS updates when online.
                5. Reduce animations in Developer Options (0.5x window/transition scale) for snappier feel.
            """.trimIndent()
            else -> """
                Offline Android Troubleshooting Quick Guide ($userName):
                1. Restart phone to reset stuck services.
                2. Toggle Airplane Mode ON for 10 seconds, then OFF for Wi-Fi/signal glitches.
                3. Verify app permissions under Settings → Apps → Permissions.
                4. Clear app cache (keeps your saved data) if an app misbehaves.
                5. Ensure sufficient free storage and battery above 20%.
            """.trimIndent()
        }
    }

    private fun buildEducationalAnswer(lower: String, lang: DetectedLang): String? {
        return when {
            lower.contains("quantum") -> if (lang == DetectedLang.ROMAN_URDU) {
                """
                    Quantum Computing (Aasan Roman Urdu):
                    • Normal computer "bits" use karta hai — ya 0 ya 1.
                    • Quantum computer "qubits" use karta hai — jo superposition ki wajah se ek hi waqt mein 0 aur 1 dono ka combination ho sakte hain!
                    • Real-life example: Maan lo maze mein rasta dhoondhna hai. Normal computer ek ek rasta try karta hai; quantum computer ek sath bohat saare possibilities explore kar sakta hai.
                    • Use cases: Nayi dawaiyan discover karna, weather modeling, aur advanced cryptography.
                """.trimIndent()
            } else {
                """
                    Quantum Computing (Simple Explanation):
                    • Classical computers store data in bits (0 or 1).
                    • Quantum computers use qubits, which leverage superposition (representing combinations of 0 and 1 simultaneously) and entanglement.
                    • Analogy: Instead of checking maze paths one by one, quantum algorithms amplify the correct paths across many possibilities at once.
                    • Key uses: Drug discovery, materials science, optimization, and cryptography.
                """.trimIndent()
            }
            lower.containsAny("ram", "cpu", "gpu", "processor") -> """
                CPU vs RAM vs GPU (Quick Offline Guide):
                • CPU (Brain): Runs instructions, apps, and everyday logic.
                • RAM (Desk): Temporary fast workspace for apps currently open — more RAM means smoother multitasking.
                • GPU (Artist): Built for parallel math — powers graphics, games, video editing previews, and AI models.
                • Storage (Cabinet): Holds your photos, videos, apps, and local Baby AI data permanently.
            """.trimIndent()
            lower.containsAny("artificial intelligence", "machine learning", "what is ai", "llm") -> """
                AI vs Machine Learning vs LLM:
                • AI: Software that performs smart tasks like speech recognition, planning, or decision-making.
                • Machine Learning: AI that learns patterns from examples/data instead of only hand-coded rules.
                • LLM (Large Language Model): A neural network trained to predict and generate natural language (like Urdu/English text or code). Running a full LLM offline needs a quantized model (.gguf/.task) and a native C++ engine.
            """.trimIndent()
            lower.containsAny("frame rate", "fps", "bitrate", "codec") -> """
                Video Basics — FPS, Bitrate & Codec:
                • FPS (Frames Per Second): 24fps = cinematic film look, 30fps = standard YouTube/talking head, 60fps = ultra-smooth gaming/sports/slow-mo.
                • Bitrate: Amount of data per second (higher Mbps = sharper detail, larger file size).
                • Codec: Compression format (H.264 works everywhere; H.265/HEVC saves ~40% space at same quality).
            """.trimIndent()
            lower.contains("photosynthesis") -> """
                Photosynthesis (Simple Science):
                Plants use sunlight, water (H₂O), and carbon dioxide (CO₂) inside chlorophyll to make glucose (food) and release oxygen (O₂).
                Formula: 6CO₂ + 6H₂O + light → C₆H₁₂O₆ + 6O₂.
            """.trimIndent()
            lower.containsAny("dns", "http", "how internet works") -> """
                How the Internet Works (Offline Summary):
                • IP Address: Every device/server has a numeric address.
                • DNS: Like a phonebook that translates domain names into IP addresses.
                • HTTP / HTTPS: The protocol browsers use to request web pages securely (HTTPS encrypts traffic with TLS).
            """.trimIndent()
            else -> null
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it) }
}
