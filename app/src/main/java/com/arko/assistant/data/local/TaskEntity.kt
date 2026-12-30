package com.arko.assistant.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.arko.assistant.data.model.TaskItem

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val notes: String = "",
    val dueLabel: String = "Today",
    val category: String = "General",
    val priority: Int = 1,
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): TaskItem = TaskItem(
        id = id,
        title = title,
        notes = notes,
        dueLabel = dueLabel,
        category = category,
        priority = priority,
        isCompleted = isCompleted,
        createdAtMs = createdAtMillis
    )
}

@Entity(tableName = "memory_notes")
data class MemoryNoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val topic: String,
    val content: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
