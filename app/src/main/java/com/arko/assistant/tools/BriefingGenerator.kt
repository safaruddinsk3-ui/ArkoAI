package com.arko.assistant.tools

import com.arko.assistant.data.model.DashboardHeadline
import com.arko.assistant.data.model.TaskItem
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Calendar

data class BriefingSummary(
    val periodEnglish: String,
    val periodBengali: String,
    val pendingCount: Int,
    val spokenPromptContext: String,
    val jsonPayload: JsonObject
)

object BriefingGenerator {

    fun generate(
        pendingTasks: List<TaskItem>,
        memoryNotes: List<String>,
        headlines: List<DashboardHeadline>,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): BriefingSummary {
        val (periodEn, periodBn) = when (hourOfDay) {
            in 5..11 -> "Good morning" to "সুপ্রভাত"
            in 12..16 -> "Good afternoon" to "শুভ অপরাহ্ণ"
            in 17..21 -> "Good evening" to "শুভ সন্ধ্যা"
            else -> "Good night" to "শুভ রাত্রি"
        }

        val sortedTasks = pendingTasks
            .filter { !it.isCompleted }
            .sortedWith(compareByDescending<TaskItem> { it.priority }.thenBy { it.createdAtMs })

        val highPriority = sortedTasks.filter { it.priority >= 2 }

        val taskLines = if (sortedTasks.isEmpty()) {
            "No pending tasks right now."
        } else {
            sortedTasks.take(6).joinToString("; ") { task ->
                val tag = if (task.priority >= 2) "[High Priority]" else "[${task.category}]"
                "$tag ${task.title} (${task.dueLabel})"
            }
        }

        val headlineLines = headlines.take(3).joinToString("; ") { "${it.category}: ${it.title}" }
        val memoryLines = if (memoryNotes.isEmpty()) "None" else memoryNotes.take(4).joinToString("; ")

        val spokenContext = buildString {
            append("$periodEn ($periodBn)! ")
            if (sortedTasks.isEmpty()) {
                append("You have zero pending tasks today. ")
            } else {
                append("You have ${sortedTasks.size} pending task(s)")
                if (highPriority.isNotEmpty()) {
                    append(", including ${highPriority.size} high-priority item(s)")
                }
                append(": $taskLines. ")
            }
            if (headlines.isNotEmpty()) {
                append("Headlines: $headlineLines.")
            }
        }

        val json = buildJsonObject {
            put("status", "ok")
            put("greeting_en", periodEn)
            put("greeting_bn", periodBn)
            put("pending_task_count", sortedTasks.size)
            put("high_priority_count", highPriority.size)
            put("pending_tasks", buildJsonArray {
                sortedTasks.take(8).forEach { task ->
                    add(buildJsonObject {
                        put("id", task.id)
                        put("title", task.title)
                        put("due", task.dueLabel)
                        put("category", task.category)
                        put("priority", task.priority)
                        if (task.notes.isNotBlank()) put("notes", task.notes)
                    })
                }
            })
            put("headlines", buildJsonArray {
                headlines.take(4).forEach { h ->
                    add(buildJsonObject {
                        put("category", h.category)
                        put("title", h.title)
                        put("subtitle", h.subtitle)
                    })
                }
            })
            put("memory_notes", buildJsonArray {
                memoryNotes.take(5).forEach { add(JsonPrimitive(it)) }
            })
            put("summary_text", spokenContext)
            put(
                "instruction",
                "Deliver a concise, warm spoken briefing in the user's preferred language (Bengali or English) covering the pending tasks, priority reminders, and top headlines."
            )
        }

        return BriefingSummary(
            periodEnglish = periodEn,
            periodBengali = periodBn,
            pendingCount = sortedTasks.size,
            spokenPromptContext = spokenContext,
            jsonPayload = json
        )
    }
}
