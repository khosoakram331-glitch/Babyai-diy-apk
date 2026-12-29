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
            assertEquals("Mujhe Rehman ne banaya hai.", (out as CommandOutcome.Handled).reply)
        }
    }
}
