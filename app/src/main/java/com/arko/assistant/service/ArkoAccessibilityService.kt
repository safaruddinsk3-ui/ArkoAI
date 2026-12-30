package com.arko.assistant.service

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.arko.assistant.tools.WhatsAppAutomationEngine
import com.arko.assistant.tools.WhatsAppAutomationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * AccessibilityService providing system-wide voice navigation actions (Home, Screenshot)
 * and UI automation capabilities for WhatsApp messaging.
 */
class ArkoAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "ArkoAccessibility"

        @Volatile
        private var instanceRef: WeakReference<ArkoAccessibilityService>? = null

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        fun currentInstance(): ArkoAccessibilityService? = instanceRef?.get()
    }

    private val whatsAppEngine: WhatsAppAutomationEngine by lazy {
        WhatsAppAutomationEngine(this)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isServiceConnected.value = true
        Log.i(TAG, "ArkoAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Active tree inspection is performed on demand by WhatsAppAutomationEngine
    }

    override fun onInterrupt() {
        Log.w(TAG, "ArkoAccessibilityService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
        _isServiceConnected.value = false
        Log.i(TAG, "ArkoAccessibilityService destroyed")
    }

    fun performGoHome(): Boolean {
        return runCatching {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }.getOrElse {
            Log.e(TAG, "Failed GLOBAL_ACTION_HOME", it)
            false
        }
    }

    fun performTakeScreenshot(): Boolean {
        return runCatching {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        }.getOrElse {
            Log.e(TAG, "Failed GLOBAL_ACTION_TAKE_SCREENSHOT", it)
            false
        }
    }

    suspend fun sendWhatsAppMessage(
        contactName: String,
        message: String
    ): WhatsAppAutomationResult {
        return whatsAppEngine.sendMessage(contactName, message)
    }
}
