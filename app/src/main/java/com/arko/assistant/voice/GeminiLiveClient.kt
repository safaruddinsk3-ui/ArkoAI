package com.arko.assistant.voice

import android.util.Log
import com.arko.assistant.config.AssistantConfig
import com.arko.assistant.data.model.LanguagePreference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

class GeminiLiveClient(
    private val okHttpClient: OkHttpClient = defaultOkHttpClient()
) {
    companion object {
        private const val TAG = "GeminiLiveClient"
        private const val SETUP_TIMEOUT_MS = 20_000L

        fun defaultOkHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .pingInterval(25, TimeUnit.SECONDS)
                .build()
        }
    }

    enum class ConnectionState {
        DISCONNECTED,
        CONNECTING,
        READY,
        ERROR
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<GeminiLiveServerEvent>(
        replay = 0,
        extraBufferCapacity = 256
    )
    val events: SharedFlow<GeminiLiveServerEvent> = _events.asSharedFlow()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var latestResumptionHandle: String? = null

    @Volatile
    private var setupReadyDeferred: CompletableDeferred<Boolean>? = null

    @Volatile
    private var intentionalClose = false

    @Volatile
    private var lastErrorMessage: String? = null

    suspend fun connect(
        apiKey: String = AssistantConfig.geminiApiKey,
        modelId: String = AssistantConfig.defaultLiveModel,
        voiceName: String = AssistantConfig.DEFAULT_VOICE_NAME,
        languagePreference: LanguagePreference = LanguagePreference.AUTO_BILINGUAL,
        tools: List<LiveToolDeclaration> = emptyList(),
        ephemeralToken: String? = null,
        useResumptionHandle: Boolean = true
    ): Result<Unit> {
        if (apiKey.isBlank() && ephemeralToken.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException("Missing Gemini API key. Paste your key on the Permissions screen.")
            )
        }

        disconnect()
        intentionalClose = false
        lastErrorMessage = null
        _connectionState.value = ConnectionState.CONNECTING

        val readySignal = CompletableDeferred<Boolean>()
        setupReadyDeferred = readySignal

        val url = AssistantConfig.buildWebSocketUrl(
            apiKey = apiKey,
            ephemeralToken = ephemeralToken
        )
        val headers = AssistantConfig.buildWebSocketHeaders(
            apiKey = apiKey,
            ephemeralToken = ephemeralToken
        )
        val setupPayload = GeminiLiveProtocol.buildSetupPayload(
            modelId = modelId,
            systemInstruction = AssistantConfig.buildSystemInstruction(languagePreference),
            voiceName = voiceName,
            tools = tools,
            resumptionHandle = if (useResumptionHandle) latestResumptionHandle else null
        )

        val requestBuilder = Request.Builder().url(url)
        headers.forEach { (name, value) ->
            requestBuilder.addHeader(name, value)
        }
        val request = requestBuilder.build()
        webSocket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    Log.d(TAG, "WebSocket opened; sending BidiGenerateContent setup")
                    webSocket.send(setupPayload)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingText(text, readySignal)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    handleIncomingText(bytes.utf8(), readySignal)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    Log.d(TAG, "WebSocket closing code=$code reason=$reason")
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    Log.d(TAG, "WebSocket closed code=$code reason=$reason")
                    if (!intentionalClose && code != 1000) {
                        val detailed = reason.ifBlank { "Live session closed (code $code)" }
                        lastErrorMessage = detailed
                        _connectionState.value = ConnectionState.ERROR
                        scope.launch {
                            _events.emit(
                                GeminiLiveServerEvent.ErrorEvent(
                                    message = detailed,
                                    code = code
                                )
                            )
                        }
                    } else {
                        _connectionState.value = ConnectionState.DISCONNECTED
                    }
                    if (!readySignal.isCompleted) {
                        readySignal.complete(false)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    val httpCode = response?.code
                    val msg = buildString {
                        if (httpCode != null) append("HTTP $httpCode: ")
                        append(t.message ?: response?.message ?: "WebSocket connection failed")
                    }
                    Log.e(TAG, "WebSocket failure: $msg", t)
                    if (!intentionalClose) {
                        lastErrorMessage = msg
                        _connectionState.value = ConnectionState.ERROR
                        scope.launch {
                            _events.emit(
                                GeminiLiveServerEvent.ErrorEvent(
                                    message = msg,
                                    code = httpCode
                                )
                            )
                        }
                    }
                    if (!readySignal.isCompleted) {
                        readySignal.complete(false)
                    }
                }
            }
        )

        val ready = withTimeoutOrNull(SETUP_TIMEOUT_MS) { readySignal.await() } == true
        return if (ready) {
            _connectionState.value = ConnectionState.READY
            Result.success(Unit)
        } else {
            val capturedError = lastErrorMessage
            val errorState = _connectionState.value == ConnectionState.ERROR
            disconnect()
            Result.failure(
                IllegalStateException(
                    capturedError ?: if (errorState) {
                        "Gemini Live rejected session configuration."
                    } else {
                        "Timed out waiting for Gemini Live setupComplete."
                    }
                )
            )
        }
    }

    private fun handleIncomingText(rawText: String, readySignal: CompletableDeferred<Boolean>) {
        val parsedEvents = GeminiLiveProtocol.parseServerMessage(rawText)
        for (event in parsedEvents) {
            when (event) {
                is GeminiLiveServerEvent.SetupComplete -> {
                    if (!readySignal.isCompleted) {
                        readySignal.complete(true)
                    }
                }
                is GeminiLiveServerEvent.SessionResumptionUpdate -> {
                    if (event.resumable && !event.newHandle.isNullOrBlank()) {
                        latestResumptionHandle = event.newHandle
                    }
                }
                is GeminiLiveServerEvent.ErrorEvent -> {
                    lastErrorMessage = event.message
                    _connectionState.value = ConnectionState.ERROR
                    if (!readySignal.isCompleted) {
                        readySignal.complete(false)
                    }
                }
                else -> Unit
            }
            _events.tryEmit(event)
        }
    }

    fun sendAudioChunk(pcmBytes: ByteArray): Boolean {
        val ws = webSocket ?: return false
        if (_connectionState.value != ConnectionState.READY) return false
        return ws.send(GeminiLiveProtocol.buildAudioInputPayload(pcmBytes))
    }

    fun sendText(text: String): Boolean {
        val ws = webSocket ?: return false
        if (_connectionState.value != ConnectionState.READY) return false
        return ws.send(GeminiLiveProtocol.buildTextInputPayload(text))
    }

    fun sendAudioStreamEnd(): Boolean {
        val ws = webSocket ?: return false
        if (_connectionState.value != ConnectionState.READY) return false
        return ws.send(GeminiLiveProtocol.buildAudioStreamEndPayload())
    }

    fun sendToolResponses(responses: List<LiveToolResponse>): Boolean {
        val ws = webSocket ?: return false
        if (responses.isEmpty()) return true
        return ws.send(GeminiLiveProtocol.buildToolResponsePayload(responses))
    }

    fun resetSessionHandle() {
        latestResumptionHandle = null
    }

    fun disconnect() {
        intentionalClose = true
        setupReadyDeferred?.cancel()
        setupReadyDeferred = null
        runCatching {
            webSocket?.close(1000, "Client closed session")
        }
        webSocket = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }
}
