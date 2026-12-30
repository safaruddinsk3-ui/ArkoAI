package com.arko.assistant.voice

import android.content.Context
import android.util.Log
import com.arko.assistant.config.AssistantConfig
import com.arko.assistant.data.model.AssistantStatus
import com.arko.assistant.data.model.LanguagePreference
import com.arko.assistant.data.model.ToolExecutionEvent
import com.arko.assistant.data.model.TranscriptEntry
import com.arko.assistant.data.model.TranscriptSpeaker
import com.arko.assistant.data.model.VoiceHudState
import com.arko.assistant.permissions.PermissionChecker
import com.arko.assistant.tools.DeviceToolRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Coordinates the full real-time voice loop across Foreground Service, AudioStreamEngine,
 * GeminiLiveClient, and DeviceToolRegistry.
 */
class VoiceSessionManager(
    context: Context,
    val toolRegistry: DeviceToolRegistry = DeviceToolRegistry(context)
) {
    companion object {
        private const val TAG = "VoiceSessionManager"
        private const val MAX_TRANSCRIPT_ITEMS = 60
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val audioEngine = AudioStreamEngine()
    private val liveClient = GeminiLiveClient()

    private val _hudState = MutableStateFlow(VoiceHudState())
    val hudState: StateFlow<VoiceHudState> = _hudState.asStateFlow()

    private var eventCollectorJob: Job? = null
    private var amplitudeCollectorJob: Job? = null
    private var reconnectJob: Job? = null

    private var activeUserTranscriptId: String? = null
    private var activeAssistantTranscriptId: String? = null
    private val activeToolJobs = mutableMapOf<String, Job>()

    init {
        amplitudeCollectorJob = scope.launch {
            launch {
                audioEngine.inputAmplitude.collect { level ->
                    _hudState.update { it.copy(userAudioLevel = level) }
                }
            }
            launch {
                audioEngine.outputAmplitude.collect { level ->
                    _hudState.update { state ->
                        val nextStatus = when {
                            !state.isSessionActive -> state.status
                            state.activeToolName != null -> AssistantStatus.EXECUTING_TOOL
                            level > 0.03f -> AssistantStatus.SPEAKING
                            state.status == AssistantStatus.SPEAKING && level <= 0.01f -> AssistantStatus.LISTENING
                            else -> state.status
                        }
                        state.copy(assistantAudioLevel = level, status = nextStatus)
                    }
                }
            }
        }
    }

    suspend fun startSession(): Result<Unit> {
        if (_hudState.value.isSessionActive) {
            return Result.success(Unit)
        }
        if (!AssistantConfig.hasApiKey) {
            val errMsg = "Gemini API key missing. Open Settings (⚙) -> paste your API key & tap Save."
            _hudState.update {
                it.copy(status = AssistantStatus.ERROR, errorBanner = errMsg, isSessionActive = false)
            }
            return Result.failure(IllegalStateException(errMsg))
        }
        if (!PermissionChecker.isMicrophoneGranted(appContext)) {
            val errMsg = "Microphone permission is required to start Arko voice listening."
            _hudState.update {
                it.copy(status = AssistantStatus.ERROR, errorBanner = errMsg, isSessionActive = false)
            }
            return Result.failure(SecurityException(errMsg))
        }

        _hudState.update {
            it.copy(
                status = AssistantStatus.CONNECTING,
                isSessionActive = true,
                isMuted = false,
                errorBanner = null,
                activeToolName = null
            )
        }

        startEventCollector()

        val connectResult = liveClient.connect(
            apiKey = AssistantConfig.geminiApiKey,
            modelId = AssistantConfig.defaultLiveModel,
            voiceName = _hudState.value.selectedVoiceName,
            languagePreference = _hudState.value.languagePreference,
            tools = toolRegistry.declarations(),
            useResumptionHandle = false
        )

        if (connectResult.isFailure) {
            val reason = connectResult.exceptionOrNull()?.message ?: "Unable to connect to Gemini Live"
            stopSessionInternal(statusAfterStop = AssistantStatus.ERROR, errorMessage = reason)
            return connectResult
        }

        audioEngine.startPlayback()
        val captureStarted = audioEngine.startCapture { pcmChunk ->
            liveClient.sendAudioChunk(pcmChunk)
        }
        if (!captureStarted) {
            val msg = "Failed to initialize microphone AudioRecord."
            stopSessionInternal(statusAfterStop = AssistantStatus.ERROR, errorMessage = msg)
            return Result.failure(IllegalStateException(msg))
        }

        _hudState.update {
            it.copy(
                status = AssistantStatus.LISTENING,
                errorBanner = null
            )
        }
        appendSystemTranscript("Connected • বাংলা বা ইংরেজিতে বলুন")
        flushPendingInitialPromptIfAny()
        return Result.success(Unit)
    }

    fun stopSession() {
        reconnectJob?.cancel()
        reconnectJob = null
        liveClient.resetSessionHandle()
        stopSessionInternal(statusAfterStop = AssistantStatus.IDLE, errorMessage = null)
    }

    fun toggleMute() {
        val nextMuted = !_hudState.value.isMuted
        audioEngine.setMuted(nextMuted)
        if (nextMuted) {
            liveClient.sendAudioStreamEnd()
        }
        _hudState.update { it.copy(isMuted = nextMuted) }
    }

    fun setLanguagePreference(preference: LanguagePreference) {
        _hudState.update { it.copy(languagePreference = preference) }
    }

    @Volatile
    private var pendingInitialPrompt: String? = null

    fun queueInitialPrompt(prompt: String) {
        val clean = prompt.trim()
        if (clean.isNotEmpty()) {
            pendingInitialPrompt = clean
        }
    }

    fun sendTextCommand(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (_hudState.value.isSessionActive) {
            dispatchUserText(clean)
        }
    }

    internal fun flushPendingInitialPromptIfAny() {
        val prompt = pendingInitialPrompt ?: return
        pendingInitialPrompt = null
        dispatchUserText(prompt)
    }

    fun reportPreflightError(message: String) {
        _hudState.update {
            it.copy(
                status = AssistantStatus.ERROR,
                errorBanner = message,
                isSessionActive = false
            )
        }
    }

    fun clearErrorBanner() {
        _hudState.update { it.copy(errorBanner = null) }
    }

    private fun dispatchUserText(text: String) {
        finalizeActiveTranscripts()
        appendTranscriptEntry(
            TranscriptEntry(
                id = UUID.randomUUID().toString(),
                speaker = TranscriptSpeaker.USER,
                text = text,
                isStreaming = false
            )
        )
        _hudState.update { it.copy(status = AssistantStatus.THINKING) }
        liveClient.sendText(text)
    }

    private fun startEventCollector() {
        eventCollectorJob?.cancel()
        eventCollectorJob = scope.launch {
            liveClient.events.collect { event ->
                when (event) {
                    is GeminiLiveServerEvent.SetupComplete -> {
                        _hudState.update { it.copy(status = AssistantStatus.LISTENING) }
                    }
                    is GeminiLiveServerEvent.ModelAudioChunk -> {
                        audioEngine.enqueueAudioOutput(event.pcmBytes)
                        _hudState.update { state ->
                            if (state.activeToolName == null) {
                                state.copy(status = AssistantStatus.SPEAKING)
                            } else {
                                state
                            }
                        }
                    }
                    is GeminiLiveServerEvent.InputTranscript -> {
                        updateStreamingTranscript(TranscriptSpeaker.USER, event.text)
                    }
                    is GeminiLiveServerEvent.OutputTranscript -> {
                        updateStreamingTranscript(TranscriptSpeaker.ASSISTANT, event.text)
                    }
                    is GeminiLiveServerEvent.ModelText -> {
                        updateStreamingTranscript(TranscriptSpeaker.ASSISTANT, event.text)
                    }
                    is GeminiLiveServerEvent.Interrupted -> {
                        audioEngine.interruptPlayback()
                        finalizeActiveTranscripts()
                        _hudState.update {
                            it.copy(status = AssistantStatus.LISTENING, activeToolName = null)
                        }
                    }
                    is GeminiLiveServerEvent.TurnComplete -> {
                        finalizeActiveTranscripts()
                        _hudState.update { state ->
                            if (state.isSessionActive && state.activeToolName == null) {
                                state.copy(status = AssistantStatus.LISTENING)
                            } else {
                                state
                            }
                        }
                    }
                    is GeminiLiveServerEvent.ToolCallRequest -> {
                        handleToolCalls(event.calls)
                    }
                    is GeminiLiveServerEvent.ToolCallCancellation -> {
                        event.ids.forEach { id ->
                            activeToolJobs.remove(id)?.cancel()
                        }
                        _hudState.update {
                            it.copy(
                                activeToolName = null,
                                status = if (it.isSessionActive) AssistantStatus.LISTENING else AssistantStatus.IDLE
                            )
                        }
                    }
                    is GeminiLiveServerEvent.GoAway -> {
                        Log.w(TAG, "Received GoAway (timeLeft=${event.timeLeft}); scheduling seamless resume")
                        scheduleSeamlessReconnect()
                    }
                    is GeminiLiveServerEvent.ErrorEvent -> {
                        Log.e(TAG, "Live API error: ${event.message} (code=${event.code})")
                        stopSessionInternal(
                            statusAfterStop = AssistantStatus.ERROR,
                            errorMessage = event.message
                        )
                    }
                    is GeminiLiveServerEvent.SessionResumptionUpdate,
                    is GeminiLiveServerEvent.Ignored -> Unit
                }
            }
        }
    }

    private fun handleToolCalls(calls: List<LiveToolCall>) {
        finalizeActiveTranscripts()
        for (call in calls) {
            val job = scope.launch {
                _hudState.update {
                    it.copy(
                        status = AssistantStatus.EXECUTING_TOOL,
                        activeToolName = call.name
                    )
                }
                val (response, outcome) = toolRegistry.execute(call)
                liveClient.sendToolResponses(listOf(response))

                val logEntry = ToolExecutionEvent(
                    id = UUID.randomUUID().toString(),
                    toolName = outcome.toolName,
                    summary = outcome.summary,
                    success = outcome.success
                )
                appendTranscriptEntry(
                    TranscriptEntry(
                        id = UUID.randomUUID().toString(),
                        speaker = TranscriptSpeaker.SYSTEM,
                        text = outcome.summary,
                        toolBadge = outcome.toolName
                    )
                )
                _hudState.update { state ->
                    state.copy(
                        activeToolName = null,
                        status = if (state.isSessionActive) AssistantStatus.THINKING else AssistantStatus.IDLE,
                        recentTools = (listOf(logEntry) + state.recentTools).take(12)
                    )
                }
                activeToolJobs.remove(call.id)
            }
            activeToolJobs[call.id] = job
        }
    }

    private fun scheduleSeamlessReconnect() {
        if (!_hudState.value.isSessionActive) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            _hudState.update { it.copy(status = AssistantStatus.CONNECTING) }
            val result = liveClient.connect(
                apiKey = AssistantConfig.geminiApiKey,
                modelId = AssistantConfig.defaultLiveModel,
                voiceName = _hudState.value.selectedVoiceName,
                languagePreference = _hudState.value.languagePreference,
                tools = toolRegistry.declarations(),
                useResumptionHandle = true
            )
            if (result.isSuccess) {
                _hudState.update { it.copy(status = AssistantStatus.LISTENING) }
            } else {
                stopSessionInternal(
                    statusAfterStop = AssistantStatus.ERROR,
                    errorMessage = result.exceptionOrNull()?.message ?: "Session reconnect failed"
                )
            }
        }
    }

    private fun updateStreamingTranscript(speaker: TranscriptSpeaker, delta: String) {
        if (delta.isEmpty()) return
        val currentId = when (speaker) {
            TranscriptSpeaker.USER -> activeUserTranscriptId
            TranscriptSpeaker.ASSISTANT -> activeAssistantTranscriptId
            TranscriptSpeaker.SYSTEM -> null
        }

        if (speaker == TranscriptSpeaker.USER && activeAssistantTranscriptId != null) {
            finalizeSpeaker(TranscriptSpeaker.ASSISTANT)
        } else if (speaker == TranscriptSpeaker.ASSISTANT && activeUserTranscriptId != null) {
            finalizeSpeaker(TranscriptSpeaker.USER)
        }

        _hudState.update { state ->
            val list = state.transcript.toMutableList()
            val idx = if (currentId != null) list.indexOfFirst { it.id == currentId } else -1
            if (idx >= 0) {
                val existing = list[idx]
                list[idx] = existing.copy(
                    text = mergeChunkText(existing.text, delta),
                    isStreaming = true
                )
            } else {
                val newId = UUID.randomUUID().toString()
                if (speaker == TranscriptSpeaker.USER) activeUserTranscriptId = newId
                if (speaker == TranscriptSpeaker.ASSISTANT) activeAssistantTranscriptId = newId
                list.add(
                    TranscriptEntry(
                        id = newId,
                        speaker = speaker,
                        text = delta.trimStart(),
                        isStreaming = true
                    )
                )
            }
            state.copy(transcript = list.takeLast(MAX_TRANSCRIPT_ITEMS))
        }
    }

    private fun mergeChunkText(existing: String, incoming: String): String {
        if (existing.isEmpty()) return incoming.trimStart()
        val needsSpace = !existing.endsWith(" ") &&
            !incoming.startsWith(" ") &&
            !incoming.startsWith(".") &&
            !incoming.startsWith(",") &&
            !incoming.startsWith("?") &&
            !incoming.startsWith("!") &&
            !incoming.startsWith("।") &&
            existing.last().isLetterOrDigit() &&
            incoming.first().isLetterOrDigit()
        return if (needsSpace) "$existing $incoming" else existing + incoming
    }

    private fun finalizeSpeaker(speaker: TranscriptSpeaker) {
        val targetId = when (speaker) {
            TranscriptSpeaker.USER -> activeUserTranscriptId.also { activeUserTranscriptId = null }
            TranscriptSpeaker.ASSISTANT -> activeAssistantTranscriptId.also { activeAssistantTranscriptId = null }
            TranscriptSpeaker.SYSTEM -> null
        } ?: return

        _hudState.update { state ->
            val updated = state.transcript.map {
                if (it.id == targetId) it.copy(isStreaming = false) else it
            }
            state.copy(transcript = updated)
        }
    }

    private fun finalizeActiveTranscripts() {
        finalizeSpeaker(TranscriptSpeaker.USER)
        finalizeSpeaker(TranscriptSpeaker.ASSISTANT)
    }

    private fun appendSystemTranscript(message: String) {
        appendTranscriptEntry(
            TranscriptEntry(
                id = UUID.randomUUID().toString(),
                speaker = TranscriptSpeaker.SYSTEM,
                text = message
            )
        )
    }

    private fun appendTranscriptEntry(entry: TranscriptEntry) {
        _hudState.update { state ->
            state.copy(transcript = (state.transcript + entry).takeLast(MAX_TRANSCRIPT_ITEMS))
        }
    }

    private fun stopSessionInternal(statusAfterStop: AssistantStatus, errorMessage: String?) {
        eventCollectorJob?.cancel()
        eventCollectorJob = null
        activeToolJobs.values.forEach { it.cancel() }
        activeToolJobs.clear()
        audioEngine.releaseAll()
        liveClient.disconnect()
        finalizeActiveTranscripts()
        _hudState.update {
            it.copy(
                status = statusAfterStop,
                isSessionActive = false,
                isMuted = false,
                activeToolName = null,
                userAudioLevel = 0f,
                assistantAudioLevel = 0f,
                errorBanner = errorMessage
            )
        }
    }
}
