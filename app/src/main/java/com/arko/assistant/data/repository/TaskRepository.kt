package com.arko.assistant.data.repository

import android.content.Context
import com.arko.assistant.data.local.ArkoDatabase
import com.arko.assistant.data.local.MemoryNoteEntity
import com.arko.assistant.data.local.TaskDao
import com.arko.assistant.data.local.TaskEntity
import com.arko.assistant.data.model.DashboardHeadline
import com.arko.assistant.data.model.TaskItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TaskRepository(
    context: Context,
    private val taskDao: TaskDao = ArkoDatabase.getInstance(context).taskDao()
) {
    private val prefs = context.applicationContext
        .getSharedPreferences("arko_prefs", Context.MODE_PRIVATE)

    val allTasksFlow: Flow<List<TaskItem>> = taskDao.observeAllTasks().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun ensureSeededOnFirstRun() {
        if (prefs.getBoolean("tasks_seeded_v1", false)) return
        if (taskDao.countTasks() == 0) {
            taskDao.insertTasks(
                listOf(
                    TaskEntity(
                        title = "Call Mom at 7:30 PM (মাকে ফোন করা)",
                        notes = "Ask about dinner & weekend plans",
                        dueLabel = "Today 7:30 PM",
                        category = "Personal",
                        priority = 2
                    ),
                    TaskEntity(
                        title = "Review project sprint notes",
                        notes = "Prepare quick 5-minute status summary",
                        dueLabel = "Today 5:00 PM",
                        category = "Work",
                        priority = 1
                    ),
                    TaskEntity(
                        title = "Pick up groceries on the way home",
                        notes = "Milk, coffee beans, and fresh fruit",
                        dueLabel = "Evening",
                        category = "Errands",
                        priority = 1
                    )
                )
            )
            taskDao.insertMemoryNote(
                MemoryNoteEntity(
                    topic = "Language Preference",
                    content = "User enjoys natural conversational Bengali (bn-BD / bn-IN) mixed smoothly with English."
                )
            )
        }
        prefs.edit().putBoolean("tasks_seeded_v1", true).apply()
    }

    suspend fun addTask(
        title: String,
        notes: String = "",
        dueLabel: String = "Today",
        category: String = "General",
        priority: Int = 1
    ): Long {
        return taskDao.insertTask(
            TaskEntity(
                title = title.trim(),
                notes = notes.trim(),
                dueLabel = dueLabel.trim().ifBlank { "Today" },
                category = category.trim().ifBlank { "General" },
                priority = priority.coerceIn(0, 2)
            )
        )
    }

    suspend fun setTaskCompleted(taskId: Long, completed: Boolean) {
        taskDao.updateCompletion(taskId, completed)
    }

    suspend fun completeMatchingTask(titleQuery: String): TaskItem? {
        val clean = titleQuery.trim().lowercase()
        if (clean.isEmpty()) return null
        val pending = taskDao.getPendingTasks()
        val match = pending.firstOrNull {
            it.title.lowercase().contains(clean) || clean.contains(it.title.lowercase())
        } ?: return null
        taskDao.updateCompletion(match.id, true)
        return match.copy(isCompleted = true).toDomain()
    }

    suspend fun deleteTask(taskId: Long) {
        taskDao.deleteById(taskId)
    }

    suspend fun getPendingTasks(): List<TaskItem> {
        return taskDao.getPendingTasks().map { it.toDomain() }
    }

    suspend fun getRecentMemorySummaries(): List<String> {
        return taskDao.getRecentMemoryNotes(limit = 6).map { "${it.topic}: ${it.content}" }
    }

    suspend fun saveMemoryNote(topic: String, content: String) {
        taskDao.insertMemoryNote(
            MemoryNoteEntity(
                topic = topic.trim().ifBlank { "Memory" },
                content = content.trim()
            )
        )
    }

    fun getTodayHeadlines(): List<DashboardHeadline> = listOf(
        DashboardHeadline(
            id = "h1",
            category = "GEMINI LIVE",
            title = "Bilingual Bangla & English Voice Active",
            subtitle = "Real-time bidirectional voice with instant interruption & tool execution.",
            timestampLabel = "Live API"
        ),
        DashboardHeadline(
            id = "h2",
            category = "AUTOMATION",
            title = "WhatsApp Hands-Free Messaging Ready",
            subtitle = "Say \"Rahim ke WhatsApp e message pathao: Ami beriyechi\" to automate.",
            timestampLabel = "Accessibility"
        ),
        DashboardHeadline(
            id = "h3",
            category = "BRIEFING",
            title = "Ask for Your Daily Spoken Briefing",
            subtitle = "Say \"আমার আজকের কাজগুলো বলো\" or \"Give me my briefing\".",
            timestampLabel = "Room DB"
        )
    )
}
