package com.arko.assistant.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arko.assistant.ArkoApplication
import com.arko.assistant.config.AssistantConfig
import com.arko.assistant.data.model.DashboardHeadline
import com.arko.assistant.data.model.LanguagePreference
import com.arko.assistant.data.model.PermissionStatusSnapshot
import com.arko.assistant.data.model.TaskItem
import com.arko.assistant.data.model.VoiceHudState
import com.arko.assistant.permissions.PermissionChecker
import com.arko.assistant.service.ArkoVoiceForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainHudViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val arkoApp = application as ArkoApplication
    private val sessionManager = arkoApp.voiceSessionManager
    private val taskRepository = arkoApp.taskRepository

    val hudState: StateFlow<VoiceHudState> = sessionManager.hudState

    private val _permissions = MutableStateFlow(PermissionChecker.snapshot(appContext))
    val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

    val tasks: StateFlow<List<TaskItem>> = taskRepository.allTasksFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val _headlines = MutableStateFlow(taskRepository.getTodayHeadlines())
    val headlines: StateFlow<List<DashboardHeadline>> = _headlines.asStateFlow()

    private val _hasApiKey = MutableStateFlow(AssistantConfig.hasApiKey)
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    val isUsingBuildConfigKey: Boolean
        get() = AssistantConfig.hasBuildConfigKey

    init {
        viewModelScope.launch {
            taskRepository.ensureSeededOnFirstRun()
        }
    }

    fun saveApiKey(key: String) {
        AssistantConfig.saveRuntimeApiKey(appContext, key)
        _hasApiKey.value = AssistantConfig.hasApiKey
    }

    fun refreshPermissions() {
        _permissions.value = PermissionChecker.snapshot(appContext)
    }

    fun toggleSession() {
        if (hudState.value.isSessionActive) {
            stopSession()
        } else {
            startSession()
        }
    }

    fun startSession() {
        refreshPermissions()
        if (!AssistantConfig.hasApiKey) {
            sessionManager.reportPreflightError(
                "Gemini API key missing. Tap Settings (⚙) -> paste your API key and tap Save."
            )
            return
        }
        if (!_permissions.value.microphoneGranted) {
            sessionManager.reportPreflightError(
                "Microphone permission is required to listen. Grant Mic permission and retry."
            )
            return
        }
        ArkoVoiceForegroundService.start(appContext)
    }

    fun stopSession() {
        ArkoVoiceForegroundService.stop(appContext)
    }

    fun toggleMute() {
        sessionManager.toggleMute()
    }

    fun sendTextCommand(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (hudState.value.isSessionActive) {
            sessionManager.sendTextCommand(clean)
        } else {
            sessionManager.queueInitialPrompt(clean)
            startSession()
        }
    }

    fun requestSpokenBriefing() {
        val prompt = when (hudState.value.languagePreference) {
            LanguagePreference.BENGALI_FIRST -> "আমার আজকের কাজ ও হেডলাইনগুলোর সংক্ষিপ্ত ব্রিফিং দাও।"
            LanguagePreference.ENGLISH_FIRST -> "Give me my daily briefing using get_briefing."
            LanguagePreference.AUTO_BILINGUAL -> "Give me today's briefing using get_briefing."
        }
        sendTextCommand(prompt)
    }

    fun addTask(title: String, dueLabel: String, category: String, priority: Int) {
        if (title.isBlank()) return
        viewModelScope.launch {
            taskRepository.addTask(
                title = title,
                dueLabel = dueLabel,
                category = category,
                priority = priority
            )
        }
    }

    fun toggleTaskCompleted(task: TaskItem) {
        viewModelScope.launch {
            taskRepository.setTaskCompleted(task.id, !task.isCompleted)
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            taskRepository.deleteTask(taskId)
        }
    }

    fun cycleLanguagePreference() {
        val current = hudState.value.languagePreference
        val values = LanguagePreference.entries
        val next = values[(values.indexOf(current) + 1) % values.size]
        sessionManager.setLanguagePreference(next)
    }

    fun dismissError() {
        sessionManager.clearErrorBanner()
    }
}
