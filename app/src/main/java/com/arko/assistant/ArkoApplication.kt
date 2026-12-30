package com.arko.assistant

import android.app.Application
import com.arko.assistant.config.AssistantConfig
import com.arko.assistant.data.repository.TaskRepository
import com.arko.assistant.tools.DeviceToolRegistry
import com.arko.assistant.voice.VoiceSessionManager

class ArkoApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        AssistantConfig.init(this)
    }

    val taskRepository: TaskRepository by lazy {
        TaskRepository(this)
    }

    val deviceToolRegistry: DeviceToolRegistry by lazy {
        DeviceToolRegistry(this, taskRepository)
    }

    val voiceSessionManager: VoiceSessionManager by lazy {
        VoiceSessionManager(this, deviceToolRegistry)
    }
}
