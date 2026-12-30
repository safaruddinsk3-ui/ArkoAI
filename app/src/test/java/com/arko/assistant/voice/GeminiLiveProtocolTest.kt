package com.arko.assistant.voice

import com.arko.assistant.config.AssistantConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class GeminiLiveProtocolTest {

    @Test
    fun `buildSetupPayload includes audio modality, transcription, and blocking tools`() {
        val payload = GeminiLiveProtocol.buildSetupPayload(
            modelId = "gemini-live-1",
            systemInstruction = "Speak Bangla and English naturally.",
            voiceName = "Aoede",
            tools = listOf(
                LiveToolDeclaration(
                    name = "open_app",
                    description = "Open app",
                    parameters = listOf(
                        ToolParameterSpec("app_name", "STRING", "App name")
                    ),
                    blocking = true
                )
            )
        )

        assertTrue(payload.contains("\"model\":\"models/gemini-live-1\""))
        assertTrue(payload.contains("\"responseModalities\":[\"AUDIO\"]"))
        assertTrue(payload.contains("\"inputAudioTranscription\":{}"))
        assertTrue(payload.contains("\"outputAudioTranscription\":{}"))
        assertTrue(payload.contains("\"behavior\":\"BLOCKING\""))
        assertTrue(payload.contains("\"name\":\"open_app\""))
    }

    @Test
    fun `parseServerMessage parses multi-part audio and output transcript in same event`() {
        val samplePcm = byteArrayOf(1, 2, 3, 4)
        val b64 = Base64.getEncoder().encodeToString(samplePcm)
        val raw = """
            {
              "serverContent": {
                "modelTurn": {
                  "parts": [
                    { "inlineData": { "mimeType": "audio/pcm;rate=24000", "data": "$b64" } }
                  ]
                },
                "inputTranscription": { "text": "ফেসবুক খোলো" },
                "outputTranscription": { "text": "অবশ্যই, ফেসবুক খুলছি।" },
                "turnComplete": true
              }
            }
        """.trimIndent()

        val events = GeminiLiveProtocol.parseServerMessage(raw)
        assertTrue(events.any { it is GeminiLiveServerEvent.ModelAudioChunk && it.pcmBytes.contentEquals(samplePcm) })
        assertTrue(events.any { it == GeminiLiveServerEvent.InputTranscript("ফেসবুক খোলো") })
        assertTrue(events.any { it == GeminiLiveServerEvent.OutputTranscript("অবশ্যই, ফেসবুক খুলছি।") })
        assertTrue(events.contains(GeminiLiveServerEvent.TurnComplete))
    }

    @Test
    fun `parseServerMessage extracts tool call arguments`() {
        val raw = """
            {
              "toolCall": {
                "functionCalls": [
                  {
                    "id": "call_42",
                    "name": "open_maps_directions",
                    "args": { "origin": "Dhanmondi", "destination": "Gulshan" }
                  }
                ]
              }
            }
        """.trimIndent()

        val events = GeminiLiveProtocol.parseServerMessage(raw)
        val toolReq = events.single() as GeminiLiveServerEvent.ToolCallRequest
        assertEquals(1, toolReq.calls.size)
        assertEquals("call_42", toolReq.calls[0].id)
        assertEquals("open_maps_directions", toolReq.calls[0].name)
        assertEquals("Dhanmondi", toolReq.calls[0].args["origin"])
        assertEquals("Gulshan", toolReq.calls[0].args["destination"])
    }

    @Test
    fun `AQ authorization keys use x-goog-api-key header without duplicate query param`() {
        val aqKey = "AQ.ExampleAuthKey1234567890"
        val url = AssistantConfig.buildWebSocketUrl(apiKey = aqKey)
        val headers = AssistantConfig.buildWebSocketHeaders(apiKey = aqKey)
        assertEquals(AssistantConfig.WS_API_KEY_ENDPOINT, url)
        assertFalse(url.contains("?key="))
        assertEquals(mapOf("x-goog-api-key" to aqKey), headers)

        val aizaKey = "AIzaExampleKey1234567890"
        assertEquals("${AssistantConfig.WS_API_KEY_ENDPOINT}?key=$aizaKey", AssistantConfig.buildWebSocketUrl(apiKey = aizaKey))
        assertTrue(AssistantConfig.buildWebSocketHeaders(apiKey = aizaKey).isEmpty())
    }
}
