package com.arko.assistant.tools

import com.arko.assistant.data.model.DashboardHeadline
import com.arko.assistant.data.model.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingGeneratorTest {

    @Test
    fun `generates morning and evening greetings with priority ordering`() {
        val tasks = listOf(
            TaskItem(id = 1, title = "Buy groceries", dueLabel = "Evening", category = "Errands", priority = 1),
            TaskItem(id = 2, title = "Call doctor", dueLabel = "Today 10 AM", category = "Health", priority = 2),
            TaskItem(id = 3, title = "Done item", dueLabel = "Today", category = "Work", priority = 2, isCompleted = true)
        )
        val headlines = listOf(
            DashboardHeadline("h1", "GEMINI LIVE", "Voice Ready", "Subtitle", "Now")
        )

        val morning = BriefingGenerator.generate(
            pendingTasks = tasks,
            memoryNotes = listOf("Language: Bangla + English"),
            headlines = headlines,
            hourOfDay = 9
        )
        assertEquals("Good morning", morning.periodEnglish)
        assertEquals("সুপ্রভাত", morning.periodBengali)
        assertEquals(2, morning.pendingCount)
        assertTrue(morning.spokenPromptContext.contains("Call doctor"))
        assertTrue(!morning.spokenPromptContext.contains("Done item"))

        val evening = BriefingGenerator.generate(
            pendingTasks = emptyList(),
            memoryNotes = emptyList(),
            headlines = headlines,
            hourOfDay = 19
        )
        assertEquals("Good evening", evening.periodEnglish)
        assertEquals("শুভ সন্ধ্যা", evening.periodBengali)
        assertEquals(0, evening.pendingCount)
    }
}
