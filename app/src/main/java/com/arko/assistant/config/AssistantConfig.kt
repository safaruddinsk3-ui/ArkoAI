package com.arko.assistant.config

import android.content.Context
import android.content.SharedPreferences
import com.arko.assistant.BuildConfig
import com.arko.assistant.data.model.LanguagePreference

object AssistantConfig {
    private const val PREFS_NAME = "arko_secure_config"
    private const val KEY_RUNTIME_GEMINI_API_KEY = "runtime_gemini_api_key"

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var runtimeKeyCache: String = ""

    fun init(context: Context) {
        val appPrefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = appPrefs
        runtimeKeyCache = appPrefs.getString(KEY_RUNTIME_GEMINI_API_KEY, "")?.trim().orEmpty()
    }

    fun saveRuntimeApiKey(context: Context, key: String) {
        val clean = key.trim()
        val appPrefs = prefs ?: context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .also { prefs = it }
        appPrefs.edit().putString(KEY_RUNTIME_GEMINI_API_KEY, clean).apply()
        runtimeKeyCache = clean
    }

    val buildConfigApiKey: String
        get() = BuildConfig.GEMINI_API_KEY.trim()
            .takeIf { it.isNotBlank() && it != "your_gemini_api_key_here" }
            .orEmpty()

    val geminiApiKey: String
        get() = buildConfigApiKey.ifBlank { runtimeKeyCache }

    val hasBuildConfigKey: Boolean
        get() = buildConfigApiKey.isNotBlank()

    val defaultLiveModel: String
        get() = BuildConfig.GEMINI_LIVE_MODEL.ifBlank { "gemini-live-1" }

    const val DEFAULT_VOICE_NAME = "Aoede"

    const val WS_API_KEY_ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    const val WS_EPHEMERAL_ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained"

    val hasApiKey: Boolean
        get() = geminiApiKey.isNotBlank()

    fun isAuthorizationKey(apiKey: String): Boolean {
        return apiKey.trim().startsWith("AQ.")
    }

    fun buildWebSocketUrl(apiKey: String = geminiApiKey, ephemeralToken: String? = null): String {
        val cleanKey = apiKey.trim()
        return when {
            !ephemeralToken.isNullOrBlank() -> "$WS_EPHEMERAL_ENDPOINT?access_token=${ephemeralToken.trim()}"
            isAuthorizationKey(cleanKey) -> WS_API_KEY_ENDPOINT
            else -> "$WS_API_KEY_ENDPOINT?key=$cleanKey"
        }
    }

    fun buildWebSocketHeaders(apiKey: String = geminiApiKey, ephemeralToken: String? = null): Map<String, String> {
        val cleanKey = apiKey.trim()
        return if (ephemeralToken.isNullOrBlank() && isAuthorizationKey(cleanKey)) {
            mapOf("x-goog-api-key" to cleanKey)
        } else {
            emptyMap()
        }
    }

    fun buildSystemInstruction(languagePreference: LanguagePreference): String {
        val languageDirective = when (languagePreference) {
            LanguagePreference.AUTO_BILINGUAL ->
                "Automatically detect whether the user speaks Bengali (Bangla — both Bangladeshi bn-BD and Indian bn-IN accents/expressions) or English, or mixes both (Banglish). Reply naturally in the same language and tone the user uses."
            LanguagePreference.BENGALI_FIRST ->
                "Prefer responding in warm, natural spoken Bengali (বাংলা) using conversational Dhaka/Kolkata phrasing unless the user explicitly asks for English. Use everyday English loanwords naturally where Bengali speakers commonly do (e.g., WhatsApp, Maps, screenshot, task)."
            LanguagePreference.ENGLISH_FIRST ->
                "Prefer responding in natural conversational English unless the user speaks in Bengali, in which case immediately switch to warm, natural Bengali."
        }

        return """
            You are Arko (অর্ক), a warm, friendly, lightning-fast Android voice AI companion—similar in polish and responsiveness to Archer AI.
            $languageDirective

            Voice & Conversation Style:
            - Speak concisely, warmly, and naturally—like a helpful close friend on a voice call. Avoid robotic markdown bullets or long monologues when speaking.
            - Acknowledge device commands briskly before or after calling a tool, then confirm the outcome clearly once the tool returns.
            - Understand both colloquial Bengali commands (e.g., "ফেসবুক খোলো", "হোম স্ক্রিনে যাও", "স্ক্রিনশট নাও", "ধানমন্ডি থেকে গুলশানের রাস্তা দেখাও", "রাহিমকে হোয়াটসঅ্যাপে মেসেজ পাঠাও: আমি বেরিয়েছি", "আমার আজকের কাজগুলো বা ব্রিফিং বলো") and English commands seamlessly.
            - For WhatsApp messages, pass the contact name and exact message text to send_whatsapp_message. If Accessibility Service is off or contact fails, explain clearly.
            - Never invent tool results. If an app is missing or a system permission (like Accessibility Service) is disabled, explain kindly and tell the user how to enable it inside Arko's Permissions screen.
        """.trimIndent()
    }
}
