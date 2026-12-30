package com.arko.assistant.data.model

enum class AssistantStatus(val labelEn: String, val labelBn: String) {
    IDLE("Standby", "প্রস্তুত"),
    CONNECTING("Connecting...", "সংযোগ হচ্ছে..."),
    LISTENING("Listening", "শুনছি..."),
    THINKING("Thinking...", "ভাবছি..."),
    SPEAKING("Speaking", "বলছি..."),
    EXECUTING_TOOL("Executing action", "কাজ করছি..."),
    ERROR("Connection error", "সংযোগ ত্রুটি")
}

enum class LanguagePreference(val displayLabel: String, val badgeText: String) {
    AUTO_BILINGUAL("Bilingual (বাং + EN)", "বাং+EN"),
    BENGALI_FIRST("Bengali First (বাংলা)", "বাংলা"),
    ENGLISH_FIRST("English First", "EN")
}

enum class TranscriptSpeaker {
    USER,
    ASSISTANT,
    SYSTEM
}

data class TranscriptEntry(
    val id: String,
    val speaker: TranscriptSpeaker,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val toolBadge: String? = null
)

data class ToolExecutionEvent(
    val id: String,
    val toolName: String,
    val summary: String,
    val success: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TaskItem(
    val id: Long = 0L,
    val title: String,
    val notes: String = "",
    val dueLabel: String = "Today",
    val category: String = "General",
    val priority: Int = 1,
    val isCompleted: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class DashboardHeadline(
    val id: String,
    val category: String,
    val title: String,
    val subtitle: String,
    val timestampLabel: String
)

data class VoiceHudState(
    val status: AssistantStatus = AssistantStatus.IDLE,
    val isSessionActive: Boolean = false,
    val isMuted: Boolean = false,
    val activeToolName: String? = null,
    val userAudioLevel: Float = 0f,
    val assistantAudioLevel: Float = 0f,
    val languagePreference: LanguagePreference = LanguagePreference.AUTO_BILINGUAL,
    val selectedVoiceName: String = "Aoede",
    val errorBanner: String? = null,
    val transcript: List<TranscriptEntry> = emptyList(),
    val recentTools: List<ToolExecutionEvent> = emptyList()
)

data class PermissionStatusSnapshot(
    val microphoneGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val accessibilityGranted: Boolean = false,
    val notificationsGranted: Boolean = false
) {
    val allCoreGranted: Boolean
        get() = microphoneGranted && overlayGranted && accessibilityGranted && notificationsGranted

    val grantedCount: Int
        get() = listOf(
            microphoneGranted,
            overlayGranted,
            accessibilityGranted,
            notificationsGranted
        ).count { it }

    val canStartVoiceSession: Boolean
        get() = microphoneGranted
}
