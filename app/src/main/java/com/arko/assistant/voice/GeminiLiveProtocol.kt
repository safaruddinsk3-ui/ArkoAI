package com.arko.assistant.voice

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Base64

data class ToolParameterSpec(
    val name: String,
    val type: String = "STRING",
    val description: String,
    val required: Boolean = true
)

data class LiveToolDeclaration(
    val name: String,
    val description: String,
    val parameters: List<ToolParameterSpec> = emptyList(),
    val blocking: Boolean = true
)

data class LiveToolCall(
    val id: String,
    val name: String,
    val args: Map<String, String>
)

data class LiveToolResponse(
    val id: String,
    val name: String,
    val response: JsonObject
)

sealed interface GeminiLiveServerEvent {
    data object SetupComplete : GeminiLiveServerEvent
    data class ModelAudioChunk(val pcmBytes: ByteArray) : GeminiLiveServerEvent
    data class InputTranscript(val text: String) : GeminiLiveServerEvent
    data class OutputTranscript(val text: String) : GeminiLiveServerEvent
    data class ModelText(val text: String) : GeminiLiveServerEvent
    data object TurnComplete : GeminiLiveServerEvent
    data object Interrupted : GeminiLiveServerEvent
    data class ToolCallRequest(val calls: List<LiveToolCall>) : GeminiLiveServerEvent
    data class ToolCallCancellation(val ids: List<String>) : GeminiLiveServerEvent
    data class SessionResumptionUpdate(val newHandle: String?, val resumable: Boolean) : GeminiLiveServerEvent
    data class GoAway(val timeLeft: String?) : GeminiLiveServerEvent
    data class ErrorEvent(val message: String, val code: Int? = null) : GeminiLiveServerEvent
    data object Ignored : GeminiLiveServerEvent
}

object GeminiLiveProtocol {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun buildSetupPayload(
        modelId: String,
        systemInstruction: String,
        voiceName: String,
        tools: List<LiveToolDeclaration>,
        resumptionHandle: String? = null
    ): String {
        val modelPath = if (modelId.startsWith("models/")) modelId else "models/$modelId"

        val root = buildJsonObject {
            put("setup", buildJsonObject {
                put("model", modelPath)
                put("generationConfig", buildJsonObject {
                    put("responseModalities", buildJsonArray {
                        add(JsonPrimitive("AUDIO"))
                    })
                    put("speechConfig", buildJsonObject {
                        put("voiceConfig", buildJsonObject {
                            put("prebuiltVoiceConfig", buildJsonObject {
                                put("voiceName", voiceName)
                            })
                        })
                    })
                    if (!modelId.contains("2.5")) {
                        put("thinkingConfig", buildJsonObject {
                            put("thinkingLevel", "MINIMAL")
                        })
                    }
                })
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject {
                            put("text", systemInstruction)
                        })
                    })
                })
                put("inputAudioTranscription", buildJsonObject {})
                put("outputAudioTranscription", buildJsonObject {})
                put("realtimeInputConfig", buildJsonObject {
                    put("automaticActivityDetection", buildJsonObject {
                        put("disabled", false)
                        put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                        put("endOfSpeechSensitivity", "END_SENSITIVITY_LOW")
                        put("prefixPaddingMs", 100)
                        put("silenceDurationMs", 450)
                    })
                })
                put("sessionResumption", buildJsonObject {
                    if (!resumptionHandle.isNullOrBlank()) {
                        put("handle", resumptionHandle)
                    }
                })
                put("contextWindowCompression", buildJsonObject {
                    put("slidingWindow", buildJsonObject {})
                })
                if (tools.isNotEmpty()) {
                    put("tools", buildJsonArray {
                        add(buildJsonObject {
                            put("functionDeclarations", buildJsonArray {
                                tools.forEach { decl ->
                                    add(buildFunctionDeclarationJson(decl))
                                }
                            })
                        })
                    })
                }
            })
        }
        return root.toString()
    }

    private fun buildFunctionDeclarationJson(decl: LiveToolDeclaration): JsonObject {
        return buildJsonObject {
            put("name", decl.name)
            put("description", decl.description)
            if (decl.blocking) {
                put("behavior", "BLOCKING")
            }
            if (decl.parameters.isNotEmpty()) {
                put("parameters", buildJsonObject {
                    put("type", "OBJECT")
                    put("properties", buildJsonObject {
                        decl.parameters.forEach { param ->
                            put(param.name, buildJsonObject {
                                put("type", param.type)
                                put("description", param.description)
                            })
                        }
                    })
                    val requiredParams = decl.parameters.filter { it.required }
                    if (requiredParams.isNotEmpty()) {
                        put("required", buildJsonArray {
                            requiredParams.forEach { add(JsonPrimitive(it.name)) }
                        })
                    }
                })
            }
        }
    }

    fun buildAudioInputPayload(pcmBytes: ByteArray): String {
        val base64Audio = Base64.getEncoder().encodeToString(pcmBytes)
        return buildJsonObject {
            put("realtimeInput", buildJsonObject {
                put("audio", buildJsonObject {
                    put("data", base64Audio)
                    put("mimeType", "audio/pcm;rate=16000")
                })
            })
        }.toString()
    }

    fun buildTextInputPayload(text: String): String {
        return buildJsonObject {
            put("realtimeInput", buildJsonObject {
                put("text", text)
            })
        }.toString()
    }

    fun buildAudioStreamEndPayload(): String {
        return buildJsonObject {
            put("realtimeInput", buildJsonObject {
                put("audioStreamEnd", true)
            })
        }.toString()
    }

    fun buildToolResponsePayload(responses: List<LiveToolResponse>): String {
        return buildJsonObject {
            put("toolResponse", buildJsonObject {
                put("functionResponses", buildJsonArray {
                    responses.forEach { resp ->
                        add(buildJsonObject {
                            put("id", resp.id)
                            put("name", resp.name)
                            put("response", resp.response)
                        })
                    }
                })
            })
        }.toString()
    }

    fun parseServerMessage(rawJson: String): List<GeminiLiveServerEvent> {
        val events = mutableListOf<GeminiLiveServerEvent>()
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return listOf(GeminiLiveServerEvent.Ignored)

        root["error"]?.let { errorElem ->
            val errObj = errorElem as? JsonObject
            val message = errObj?.get("message")?.jsonPrimitive?.content ?: errorElem.toString()
            val code = errObj?.get("code")?.jsonPrimitive?.content?.toIntOrNull()
            events += GeminiLiveServerEvent.ErrorEvent(message = message, code = code)
            return events
        }

        if (root.containsKey("setupComplete")) {
            events += GeminiLiveServerEvent.SetupComplete
        }

        (root["serverContent"] as? JsonObject)?.let { serverContent ->
            if (serverContent["interrupted"]?.jsonPrimitive?.booleanOrNull == true) {
                events += GeminiLiveServerEvent.Interrupted
            }

            (serverContent["inputTranscription"] as? JsonObject)?.let { inputTrans ->
                val text = inputTrans["text"]?.jsonPrimitive?.content
                if (!text.isNullOrEmpty()) {
                    events += GeminiLiveServerEvent.InputTranscript(text)
                }
            }

            (serverContent["outputTranscription"] as? JsonObject)?.let { outputTrans ->
                val text = outputTrans["text"]?.jsonPrimitive?.content
                if (!text.isNullOrEmpty()) {
                    events += GeminiLiveServerEvent.OutputTranscript(text)
                }
            }

            (serverContent["modelTurn"] as? JsonObject)?.let { modelTurn ->
                val parts = modelTurn["parts"] as? JsonArray
                parts?.forEach { partElem ->
                    val part = partElem as? JsonObject ?: return@forEach
                    (part["inlineData"] as? JsonObject)?.let { inlineData ->
                        val mime = inlineData["mimeType"]?.jsonPrimitive?.content.orEmpty()
                        val b64 = inlineData["data"]?.jsonPrimitive?.content
                        if (!b64.isNullOrEmpty() && mime.startsWith("audio/pcm")) {
                            runCatching { Base64.getDecoder().decode(b64) }.getOrNull()?.let { pcm ->
                                events += GeminiLiveServerEvent.ModelAudioChunk(pcm)
                            }
                        }
                    }
                    part["text"]?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }?.let { txt ->
                        events += GeminiLiveServerEvent.ModelText(txt)
                    }
                }
            }

            if (serverContent["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) {
                events += GeminiLiveServerEvent.TurnComplete
            }
        }

        (root["toolCall"] as? JsonObject)?.let { toolCallObj ->
            val calls = (toolCallObj["functionCalls"] as? JsonArray)?.mapNotNull { fcElem ->
                val fc = fcElem as? JsonObject ?: return@mapNotNull null
                val name = fc["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val id = fc["id"]?.jsonPrimitive?.content ?: "${name}_${System.currentTimeMillis()}"
                val argsObj = fc["args"] as? JsonObject
                val parsedArgs = argsObj?.entries?.associate { (k, v) ->
                    k to jsonElementToString(v)
                }.orEmpty()
                LiveToolCall(id = id, name = name, args = parsedArgs)
            }.orEmpty()
            if (calls.isNotEmpty()) {
                events += GeminiLiveServerEvent.ToolCallRequest(calls)
            }
        }

        (root["toolCallCancellation"] as? JsonObject)?.let { cancelObj ->
            val ids = (cancelObj["ids"] as? JsonArray)?.mapNotNull {
                runCatching { it.jsonPrimitive.content }.getOrNull()
            }.orEmpty()
            if (ids.isNotEmpty()) {
                events += GeminiLiveServerEvent.ToolCallCancellation(ids)
            }
        }

        (root["sessionResumptionUpdate"] as? JsonObject)?.let { resumeObj ->
            val handle = resumeObj["newHandle"]?.jsonPrimitive?.content
            val resumable = resumeObj["resumable"]?.jsonPrimitive?.booleanOrNull ?: false
            events += GeminiLiveServerEvent.SessionResumptionUpdate(handle, resumable)
        }

        (root["goAway"] as? JsonObject)?.let { goAwayObj ->
            val timeLeft = goAwayObj["timeLeft"]?.jsonPrimitive?.content
            events += GeminiLiveServerEvent.GoAway(timeLeft)
        }

        return if (events.isEmpty()) listOf(GeminiLiveServerEvent.Ignored) else events
    }

    private fun jsonElementToString(elem: JsonElement): String {
        return if (elem is JsonPrimitive) {
            elem.content
        } else {
            elem.toString()
        }
    }
}
