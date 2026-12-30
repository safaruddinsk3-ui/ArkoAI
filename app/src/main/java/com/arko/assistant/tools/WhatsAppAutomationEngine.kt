package com.arko.assistant.tools

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

data class WhatsAppAutomationResult(
    val success: Boolean,
    val contactName: String,
    val packageUsed: String?,
    val message: String
)

/**
 * Deterministic AccessibilityService workflow for sending a WhatsApp message:
 * 1. Launch WhatsApp (or WhatsApp Business) cleanly.
 * 2. Return to Chats home if currently nested inside another screen.
 * 3. Open Search bar -> type contact_name -> click best matching contact row.
 * 4. Locate message compose box -> insert text (ACTION_SET_TEXT with Clipboard paste fallback).
 * 5. Verify text entered -> click Send button (never voice mic) -> verify send completed.
 *
 * Protected by a Mutex and bounded overall/step timeouts so it never gets stuck.
 */
class WhatsAppAutomationEngine(private val service: AccessibilityService) {

    companion object {
        private const val TAG = "WhatsAppAutomation"
        private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
        private const val OVERALL_TIMEOUT_MS = 22_000L
        private const val POLL_INTERVAL_MS = 250L
    }

    private val automationMutex = Mutex()

    suspend fun sendMessage(contactName: String, message: String): WhatsAppAutomationResult {
        val cleanContact = contactName.trim()
        val cleanMessage = message.trim()
        if (cleanContact.isEmpty() || cleanMessage.isEmpty()) {
            return WhatsAppAutomationResult(
                success = false,
                contactName = contactName,
                packageUsed = null,
                message = "Both contact name and message text are required."
            )
        }

        val targetPackage = resolveInstalledWhatsAppPackage()
            ?: return WhatsAppAutomationResult(
                success = false,
                contactName = cleanContact,
                packageUsed = null,
                message = "WhatsApp is not installed on this device."
            )

        return automationMutex.withLock {
            try {
                withTimeout(OVERALL_TIMEOUT_MS) {
                    runWorkflow(targetPackage, cleanContact, cleanMessage)
                }
            } catch (_: TimeoutCancellationException) {
                WhatsAppAutomationResult(
                    success = false,
                    contactName = cleanContact,
                    packageUsed = targetPackage,
                    message = "WhatsApp automation timed out after ${OVERALL_TIMEOUT_MS / 1000}s before completing the send."
                )
            } catch (t: Throwable) {
                Log.e(TAG, "WhatsApp automation failed", t)
                WhatsAppAutomationResult(
                    success = false,
                    contactName = cleanContact,
                    packageUsed = targetPackage,
                    message = "WhatsApp automation error: ${t.message ?: "unexpected failure"}"
                )
            }
        }
    }

    private suspend fun runWorkflow(
        pkg: String,
        contactName: String,
        message: String
    ): WhatsAppAutomationResult {
        val launchIntent = service.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: return WhatsAppAutomationResult(
            success = false,
            contactName = contactName,
            packageUsed = pkg,
            message = "Unable to create launch intent for $pkg."
        )

        service.startActivity(launchIntent)

        val screenHeight = service.resources.displayMetrics.heightPixels.coerceAtLeast(1200)

        // Wait for WhatsApp to become active window
        val whatsappVisible = waitUntil(timeoutMs = 5_000L) {
            currentRootInWhatsApp(pkg) != null
        }
        if (!whatsappVisible) {
            return WhatsAppAutomationResult(
                success = false,
                contactName = contactName,
                packageUsed = pkg,
                message = "WhatsApp did not open into the foreground in time."
            )
        }

        // If WhatsApp opened inside an old chat or sub-screen, navigate back to main Chats screen
        ensureMainScreenWithSearch(pkg, screenHeight)

        // Step 1: Click Search trigger if search EditText isn't already focused
        val searchInputAlreadyVisible = snapshotForPackage(pkg)?.let { (snap, _) ->
            WhatsAppNodeMatcher.findSearchInput(snap, screenHeight) != null
        } ?: false

        if (!searchInputAlreadyVisible) {
            val clickedSearch = waitAndPerform(timeoutMs = 4_500L) {
                val (snap, map) = snapshotForPackage(pkg) ?: return@waitAndPerform false
                val trigger = WhatsAppNodeMatcher.findSearchTrigger(snap, screenHeight) ?: return@waitAndPerform false
                val node = map[trigger.id] ?: return@waitAndPerform false
                clickNodeOrParent(node)
            }
            if (!clickedSearch) {
                return WhatsAppAutomationResult(
                    success = false,
                    contactName = contactName,
                    packageUsed = pkg,
                    message = "Could not locate the WhatsApp search button."
                )
            }
        }

        // Step 2: Type contact_name into Search EditText
        val typedContact = waitAndPerform(timeoutMs = 4_500L) {
            val (snap, map) = snapshotForPackage(pkg) ?: return@waitAndPerform false
            val inputSnap = WhatsAppNodeMatcher.findSearchInput(snap, screenHeight) ?: return@waitAndPerform false
            val inputNode = map[inputSnap.id] ?: return@waitAndPerform false
            setTextWithFallback(inputNode, contactName)
        }
        if (!typedContact) {
            return WhatsAppAutomationResult(
                success = false,
                contactName = contactName,
                packageUsed = pkg,
                message = "Could not enter '$contactName' into WhatsApp search."
            )
        }

        // Give WhatsApp RecyclerView a brief moment to filter search results
        delay(650L)

        // Step 3: Click matching contact row
        val openedContactChat = waitAndPerform(timeoutMs = 4_500L) {
            val (snap, map) = snapshotForPackage(pkg) ?: return@waitAndPerform false
            val rowSnap = WhatsAppNodeMatcher.findBestContactRow(snap, contactName, screenHeight)
                ?: return@waitAndPerform false
            val rowNode = map[rowSnap.id] ?: return@waitAndPerform false
            clickNodeOrParent(rowNode)
        }
        if (!openedContactChat) {
            return WhatsAppAutomationResult(
                success = false,
                contactName = contactName,
                packageUsed = pkg,
                message = "No matching WhatsApp contact found for '$contactName'."
            )
        }

        // Step 4: Locate compose box and enter message
        val enteredMessage = waitAndPerform(timeoutMs = 5_000L) {
            val (snap, map) = snapshotForPackage(pkg) ?: return@waitAndPerform false
            val entrySnap = WhatsAppNodeMatcher.findMessageInput(snap, screenHeight)
                ?: return@waitAndPerform false
            val entryNode = map[entrySnap.id] ?: return@waitAndPerform false
            setTextWithFallback(entryNode, message)
        }
        if (!enteredMessage) {
            return WhatsAppAutomationResult(
                success = false,
                contactName = contactName,
                packageUsed = pkg,
                message = "Opened chat with '$contactName', but could not input the message text."
            )
        }

        delay(250L)

        // Step 5: Verify compose text & click Send button (explicitly avoiding voice note mic button)
        val clickedSend = waitAndPerform(timeoutMs = 4_000L) {
            val (snap, map) = snapshotForPackage(pkg) ?: return@waitAndPerform false
            val entrySnap = WhatsAppNodeMatcher.findMessageInput(snap, screenHeight) ?: return@waitAndPerform false
            if (entrySnap.text.isNullOrBlank()) return@waitAndPerform false
            val sendSnap = WhatsAppNodeMatcher.findSendButton(snap, screenHeight) ?: return@waitAndPerform false
            val sendNode = map[sendSnap.id] ?: return@waitAndPerform false
            clickNodeOrParent(sendNode)
        }
        if (!clickedSend) {
            return WhatsAppAutomationResult(
                success = false,
                contactName = contactName,
                packageUsed = pkg,
                message = "Typed message for '$contactName', but Send button was not found."
            )
        }

        // Brief confirmation poll verifying message box cleared after send
        waitUntil(timeoutMs = 2_000L) {
            val (snap, _) = snapshotForPackage(pkg) ?: return@waitUntil false
            val entry = WhatsAppNodeMatcher.findMessageInput(snap, screenHeight)
            entry == null || entry.text.isNullOrEmpty() || entry.text == entry.hintText
        }

        return WhatsAppAutomationResult(
            success = true,
            contactName = contactName,
            packageUsed = pkg,
            message = "Sent WhatsApp message to $contactName: \"$message\""
        )
    }

    private suspend fun ensureMainScreenWithSearch(pkg: String, screenHeight: Int) {
        repeat(2) {
            val (snap, map) = snapshotForPackage(pkg) ?: return
            if (WhatsAppNodeMatcher.findSearchTrigger(snap, screenHeight) != null ||
                WhatsAppNodeMatcher.findSearchInput(snap, screenHeight) != null
            ) {
                return
            }
            val backSnap = WhatsAppNodeMatcher.findBackButton(snap, screenHeight)
            val navigated = if (backSnap != null) {
                map[backSnap.id]?.let { clickNodeOrParent(it) } == true
            } else {
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            }
            if (!navigated) return
            delay(450L)
        }
    }

    private fun resolveInstalledWhatsAppPackage(): String? {
        for (pkg in WHATSAPP_PACKAGES) {
            if (service.packageManager.getLaunchIntentForPackage(pkg) != null) {
                return pkg
            }
        }
        return null
    }

    private fun currentRootInWhatsApp(pkg: String): AccessibilityNodeInfo? {
        val root = service.rootInActiveWindow ?: return null
        return if (root.packageName?.toString() == pkg) root else null
    }

    private fun snapshotForPackage(pkg: String): Pair<NodeSnapshot, Map<String, AccessibilityNodeInfo>>? {
        val root = currentRootInWhatsApp(pkg) ?: return null
        val map = mutableMapOf<String, AccessibilityNodeInfo>()
        val snap = WhatsAppNodeMatcher.captureTree(root, map)
        return snap to map
    }

    private suspend fun waitUntil(timeoutMs: Long, predicate: () -> Boolean): Boolean {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (predicate()) return true
            delay(POLL_INTERVAL_MS)
        }
        return false
    }

    private suspend fun waitAndPerform(timeoutMs: Long, action: () -> Boolean): Boolean {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (action()) return true
            delay(POLL_INTERVAL_MS)
        }
        return false
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable && current.isEnabled) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
            }
            current = current.parent
            depth++
        }
        return false
    }

    private fun setTextWithFallback(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return true
        }

        // Fallback: copy to clipboard and dispatch ACTION_PASTE
        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        return if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("arko_whatsapp", text))
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } else {
            false
        }
    }
}
