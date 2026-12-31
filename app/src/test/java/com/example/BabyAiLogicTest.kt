package com.example

import com.example.core.CommandOutcome
import com.example.core.DetectedLang
import com.example.core.DeviceActionsHelper
import com.example.core.MathEvaluator
import com.example.core.OfflineCommandEngine
import com.example.core.PendingSensitiveAction
import com.example.data.local.LanguageMode
import com.example.data.local.MemoryFactEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BabyAiLogicTest {

    @Test
    fun mathEvaluator_handlesPrecedenceAndParentheses() {
        val result = MathEvaluator.evaluateStrict("(10 + 5) * 4 / 2")
        assertTrue(result.isSuccess)
        assertEquals("30", result.getOrThrow().formatted)
    }

    @Test
    fun mathEvaluator_handlesPercentagesAndRomanUrdu() {
        val pct = MathEvaluator.tryEvaluateNatural("Calculate 15% of 2400")
        assertNotNull(pct)
        assertEquals("360", pct!!.formatted)

        val ruPct = MathEvaluator.tryEvaluateNatural("500 ka 20 percent batao")
        assertNotNull(ruPct)
        assertEquals("100", ruPct!!.formatted)

        val ruMul = MathEvaluator.tryEvaluateNatural("12 zarb 8")
        assertNotNull(ruMul)
        assertEquals("96", ruMul!!.formatted)
    }

    @Test
    fun mathEvaluator_doesNotHijackDatesPhoneNumbersOrWordsWithX() {
        assertNull(MathEvaluator.tryEvaluateNatural("Meeting on 2026-12-29"))
        assertNull(MathEvaluator.tryEvaluateNatural("Call 0300-1234567"))
        assertNull(MathEvaluator.tryEvaluateNatural("Please fix my Android phone"))
        assertNotNull(MathEvaluator.tryEvaluateNatural("6x8"))
        assertEquals("48", MathEvaluator.tryEvaluateNatural("6x8")!!.formatted)
    }

    @Test
    fun mathEvaluator_rejectsDivisionByZero() {
        val result = MathEvaluator.evaluateStrict("25 / 0")
        assertTrue(result.isFailure)
    }

    @Test
    fun commandEngine_handlesMultilingualGreetingsNotesMemoryAndAlarmConfirmation() {
        val context = RuntimeEnvironment.getApplication()
        val engine = OfflineCommandEngine(DeviceActionsHelper(context))

        val greetingEn = engine.process(
            rawInput = "Hello",
            userName = "Rehman",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(greetingEn is CommandOutcome.Handled)
        assertTrue((greetingEn as CommandOutcome.Handled).reply.contains("Baby AI"))
        assertTrue(greetingEn.reply.contains("Rehman"))

        val greetingUr = engine.process(
            rawInput = "السلام علیکم",
            userName = "Rehman",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(greetingUr is CommandOutcome.Handled)
        assertEquals(DetectedLang.URDU, (greetingUr as CommandOutcome.Handled).language)

        val note = engine.process(
            rawInput = "note: buy camera tripod",
            userName = "Rehman",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(note is CommandOutcome.Handled)
        assertEquals("buy camera tripod", (note as CommandOutcome.Handled).saveNote?.second)

        val memRecall = engine.process(
            rawInput = "What do you remember about me?",
            userName = "Rehman",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = listOf(MemoryFactEntity(key = "Channel", value = "Tech tutorials")),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(memRecall is CommandOutcome.Handled)
        assertTrue((memRecall as CommandOutcome.Handled).reply.contains("Tech tutorials"))

        val alarm = engine.process(
            rawInput = "Set alarm for 7:30 AM",
            userName = "Rehman",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(alarm is CommandOutcome.ConfirmRequired)
        val action = (alarm as CommandOutcome.ConfirmRequired).action as PendingSensitiveAction.SetAlarm
        assertEquals(7, action.hour)
        assertEquals(30, action.minute)
    }

    @Test
    fun offlineAssistantEngine_handlesUnitsYouTubeCodeAndAndroidFixes() {
        val conv = com.example.core.OfflineAssistantEngine.answerOffline(
            prompt = "10 km to miles",
            userName = "Rehman",
            lang = DetectedLang.ENGLISH,
            memories = emptyList(),
            notes = emptyList(),
            tasks = emptyList()
        )
        assertTrue(conv.contains("6.21 miles"))

        val yt = com.example.core.OfflineAssistantEngine.answerOffline(
            prompt = "youtube ideas for video editing",
            userName = "Rehman",
            lang = DetectedLang.ROMAN_URDU,
            memories = emptyList(),
            notes = emptyList(),
            tasks = emptyList()
        )
        assertTrue(yt.contains("YouTube Offline Content Pack"))

        val code = com.example.core.OfflineAssistantEngine.answerOffline(
            prompt = "python code script",
            userName = "Rehman",
            lang = DetectedLang.ENGLISH,
            memories = emptyList(),
            notes = emptyList(),
            tasks = emptyList()
        )
        assertTrue(code.contains("```python"))

        val battery = com.example.core.OfflineAssistantEngine.answerOffline(
            prompt = "phone battery drain fast",
            userName = "Rehman",
            lang = DetectedLang.ENGLISH,
            memories = emptyList(),
            notes = emptyList(),
            tasks = emptyList()
        )
        assertTrue(battery.contains("Battery"))

        val noteSearch = com.example.core.OfflineAssistantEngine.answerOffline(
            prompt = "search note camera",
            userName = "Rehman",
            lang = DetectedLang.ENGLISH,
            memories = emptyList(),
            notes = listOf(com.example.data.local.NoteEntity(title = "Gear", content = "Buy camera tripod")),
            tasks = emptyList()
        )
        assertTrue(noteSearch.contains("Buy camera tripod"))
    }

    @Test
    fun creatorAttribution_returnsExactRehmanLine() {
        val context = RuntimeEnvironment.getApplication()
        val engine = OfflineCommandEngine(DeviceActionsHelper(context))
        listOf("Who created you?", "Tumhe kisne banaya?", "تمہیں کس نے بنایا؟").forEach { query ->
            val out = engine.process(
                rawInput = query,
                userName = "Rehman",
                languageMode = LanguageMode.AUTO,
                confirmSensitive = true,
                memoryEnabled = true,
                existingMemories = emptyList(),
                existingNotes = emptyList(),
                existingTasks = emptyList()
            )
            assertTrue("Expected Handled for '$query'", out is CommandOutcome.Handled)
            assertEquals("Mujhe Rehman Khosa ne banaya hai.", (out as CommandOutcome.Handled).reply)
        }
    }

    @Test
    fun sanitizeHistoryForChat_dropsLeadingModelSystemErrorsAndDuplicateCurrentPrompt() {
        val raw = listOf(
            com.example.data.local.ChatMessageEntity(id = 1, role = "assistant", text = "Welcome!", source = "offline_cmd"),
            com.example.data.local.ChatMessageEntity(id = 2, role = "user", text = "سلام", source = "user"),
            com.example.data.local.ChatMessageEntity(id = 3, role = "assistant", text = "Error happened", source = "system_info"),
            com.example.data.local.ChatMessageEntity(id = 4, role = "user", text = "کیسی ہو؟", source = "user"),
            com.example.data.local.ChatMessageEntity(id = 5, role = "assistant", text = "میں ٹھیک ہوں، آپ کیسے ہیں؟", source = "online_ai"),
            com.example.data.local.ChatMessageEntity(id = 6, role = "user", text = "مجھے کہانی سناؤ", source = "user")
        )
        val turns = com.example.core.sanitizeHistoryForChat(raw, currentPrompt = "مجھے کہانی سناؤ")
        assertEquals(2, turns.size)
        assertEquals("user" to "کیسی ہو؟", turns[0])
        assertEquals("model" to "میں ٹھیک ہوں، آپ کیسے ہیں؟", turns[1])
    }

    @Test
    fun urduCommands_replyInUrduWithoutSwitchingToEnglish() {
        val context = RuntimeEnvironment.getApplication()
        val engine = OfflineCommandEngine(DeviceActionsHelper(context))

        val tasksOut = engine.process(
            rawInput = "میرے ٹاسک دکھاؤ",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(tasksOut is CommandOutcome.Handled)
        val tasksReply = (tasksOut as CommandOutcome.Handled).reply
        assertTrue("Expected Urdu script reply, got: $tasksReply", tasksReply.any { it in '\u0600'..'\u06FF' })

        val alarmOut = engine.process(
            rawInput = "صبح 7 بجے کا الارم لگاؤ",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(alarmOut is CommandOutcome.ConfirmRequired)
        val alarmPreview = (alarmOut as CommandOutcome.ConfirmRequired).previewReply
        assertTrue("Expected Urdu alarm confirmation, got: $alarmPreview", alarmPreview.any { it in '\u0600'..'\u06FF' })
    }

    @Test
    fun offlineFallback_honestlyExplainsInternetRequirementInUrduAndRomanUrdu() {
        val ur = com.example.core.OfflineAssistantEngine.answerOffline(
            prompt = "پاکستان کے بارے میں بتاؤ",
            userName = "Rehman Khosa",
            lang = DetectedLang.URDU,
            memories = emptyList(),
            notes = emptyList(),
            tasks = emptyList()
        )
        assertTrue(ur.contains("انٹرنیٹ"))
        assertTrue(ur.contains("GGUF"))

        val ru = com.example.core.OfflineAssistantEngine.answerOffline(
            prompt = "mera din kaisa hoga",
            userName = "Rehman Khosa",
            lang = DetectedLang.ROMAN_URDU,
            memories = emptyList(),
            notes = emptyList(),
            tasks = emptyList()
        )
        assertTrue(ru.contains("internet", ignoreCase = true))
    }

    @Test
    fun defaultSettings_enableOnlineAiAndRehmanKhosaName() {
        val defaults = com.example.data.local.BabyAiSettings()
        assertEquals("Rehman Khosa", defaults.userName)
        assertEquals(false, defaults.offlineOnlyMode)
        assertEquals(true, defaults.useNaturalCloudVoice)
        assertEquals(false, defaults.continuousVoiceMode)
    }

    @Test
    fun smartVoiceCommands_routeLanguageSearchAppBuildingCalculatorAndReminders() {
        val context = RuntimeEnvironment.getApplication()
        val engine = OfflineCommandEngine(DeviceActionsHelper(context))

        val switchUrdu = engine.process(
            rawInput = "Baby, Urdu mein mujh se baat karo",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.ENGLISH,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(switchUrdu is CommandOutcome.Handled)
        assertEquals(LanguageMode.URDU, (switchUrdu as CommandOutcome.Handled).switchLanguageMode)

        val searchCmd = engine.process(
            rawInput = "Baby, internet par search karo Pakistan weather",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(searchCmd is CommandOutcome.PassToAiBrain)
        val searchPass = searchCmd as CommandOutcome.PassToAiBrain
        assertTrue(searchPass.forceWebSearch)
        assertTrue(searchPass.effectivePrompt.contains("Pakistan weather", ignoreCase = true))

        val appBuildCmd = engine.process(
            rawInput = "Baby, mere liye aik Android app banao",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(appBuildCmd is CommandOutcome.PassToAiBrain)
        assertTrue((appBuildCmd as CommandOutcome.PassToAiBrain).codingFocus)

        val calcCmd = engine.process(
            rawInput = "Baby, calculator kholo",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(calcCmd is CommandOutcome.Handled || calcCmd is CommandOutcome.ConfirmRequired)
        if (calcCmd is CommandOutcome.Handled) {
            assertTrue(calcCmd.openBuiltInCalculator)
        }

        val remindCmd = engine.process(
            rawInput = "Baby, mujhe reminder do namaz parhni hai",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(remindCmd is CommandOutcome.Handled)
        val saved = (remindCmd as CommandOutcome.Handled).saveTask
        assertNotNull(saved)
        assertTrue(saved!!.second)
        assertTrue(saved.first.contains("namaz", ignoreCase = true))
    }

    @Test
    fun shouldUseLiveWebSearch_detectsPakistaniUrduAndEnglishQueries() {
        assertTrue(com.example.core.shouldUseLiveWebSearch("Pakistan weather today"))
        assertTrue(com.example.core.shouldUseLiveWebSearch("aaj ki taza khabar"))
        assertTrue(com.example.core.shouldUseLiveWebSearch("ڈالر ریٹ کیا ہے"))
        assertTrue(!com.example.core.shouldUseLiveWebSearch("write a kotlin function to reverse a string"))
    }

    @Test
    fun localSearchQueries_doNotHijackIntoOnlineWebSearch() {
        val context = RuntimeEnvironment.getApplication()
        val engine = OfflineCommandEngine(DeviceActionsHelper(context))

        val fileSearch = engine.process(
            rawInput = "search file report",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(fileSearch is CommandOutcome.Handled)
        assertTrue((fileSearch as CommandOutcome.Handled).triggerFileSearch)

        val noteSearch = engine.process(
            rawInput = "search note camera",
            userName = "Rehman Khosa",
            languageMode = LanguageMode.AUTO,
            confirmSensitive = true,
            memoryEnabled = true,
            existingMemories = emptyList(),
            existingNotes = emptyList(),
            existingTasks = emptyList()
        )
        assertTrue(noteSearch is CommandOutcome.PassToAiBrain)
        assertEquals(false, (noteSearch as CommandOutcome.PassToAiBrain).forceWebSearch)
    }
}
