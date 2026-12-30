package com.arko.assistant.tools

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

data class NodeSnapshot(
    val id: String,
    val viewIdResourceName: String?,
    val className: String?,
    val text: String?,
    val contentDescription: String?,
    val hintText: String?,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isEnabled: Boolean,
    val isVisibleToUser: Boolean,
    val boundsTop: Int,
    val boundsBottom: Int,
    val boundsLeft: Int,
    val boundsRight: Int,
    val children: List<NodeSnapshot> = emptyList()
)

/**
 * Pure Kotlin accessibility tree matcher with multi-tier node-matching fallbacks
 * for WhatsApp & WhatsApp Business across Android versions and Bangla/English locales.
 */
object WhatsAppNodeMatcher {

    private val SEARCH_TRIGGER_IDS = setOf(
        "com.whatsapp:id/menuitem_search",
        "com.whatsapp.w4b:id/menuitem_search",
        "com.whatsapp:id/search_bar",
        "com.whatsapp.w4b:id/search_bar",
        "com.whatsapp:id/my_search_bar",
        "com.whatsapp.w4b:id/my_search_bar",
        "com.whatsapp:id/search_icon",
        "com.whatsapp.w4b:id/search_icon"
    )

    private val SEARCH_INPUT_IDS = setOf(
        "com.whatsapp:id/search_src_text",
        "com.whatsapp.w4b:id/search_src_text",
        "com.whatsapp:id/search_et",
        "com.whatsapp.w4b:id/search_et",
        "com.whatsapp:id/search_bar_text",
        "com.whatsapp.w4b:id/search_bar_text"
    )

    private val CONTACT_ROW_TEXT_IDS = setOf(
        "com.whatsapp:id/conversations_row_contact_name",
        "com.whatsapp.w4b:id/conversations_row_contact_name",
        "com.whatsapp:id/contactpicker_row_name",
        "com.whatsapp.w4b:id/contactpicker_row_name",
        "com.whatsapp:id/name",
        "com.whatsapp.w4b:id/name"
    )

    private val MESSAGE_INPUT_IDS = setOf(
        "com.whatsapp:id/entry",
        "com.whatsapp.w4b:id/entry",
        "com.whatsapp:id/message_entry",
        "com.whatsapp.w4b:id/message_entry"
    )

    private val SEND_BUTTON_IDS = setOf(
        "com.whatsapp:id/send",
        "com.whatsapp.w4b:id/send"
    )

    private val VOICE_NOTE_IDS = setOf(
        "com.whatsapp:id/voice_note_btn",
        "com.whatsapp.w4b:id/voice_note_btn"
    )

    private val BACK_BUTTON_IDS = setOf(
        "com.whatsapp:id/whatsapp_toolbar_home",
        "com.whatsapp.w4b:id/whatsapp_toolbar_home",
        "com.whatsapp:id/back",
        "com.whatsapp.w4b:id/back"
    )

    fun findSearchTrigger(root: NodeSnapshot, screenHeightPx: Int): NodeSnapshot? {
        val all = flatten(root).filter { it.isVisibleToUser && it.isEnabled }

        // Tier 1: Known WhatsApp search IDs
        all.firstOrNull { it.viewIdResourceName in SEARCH_TRIGGER_IDS }?.let { return it }

        // Tier 2: Content description / text fallback in English & Bengali
        return all.firstOrNull { node ->
            val desc = node.contentDescription.orEmpty().lowercase(Locale.ROOT)
            val txt = node.text.orEmpty().lowercase(Locale.ROOT)
            val hint = node.hintText.orEmpty().lowercase(Locale.ROOT)
            val topHeader = node.boundsTop < (screenHeightPx * 0.32f)
            topHeader && (node.isClickable || node.isEditable) && (
                desc.contains("search") || desc.contains("খুঁজুন") ||
                    txt.contains("search") || txt.contains("ask meta ai") ||
                    hint.contains("search") || hint.contains("খুঁজুন")
                )
        }
    }

    fun findSearchInput(root: NodeSnapshot, screenHeightPx: Int): NodeSnapshot? {
        val all = flatten(root).filter { it.isVisibleToUser && it.isEnabled }

        // Tier 1: Explicit search EditText IDs
        all.firstOrNull { it.viewIdResourceName in SEARCH_INPUT_IDS && it.isEditable }
            ?.let { return it }

        // Tier 2: Any editable EditText in the upper 35% of the screen
        return all.firstOrNull { node ->
            node.isEditable &&
                node.className.orEmpty().contains("EditText", ignoreCase = true) &&
                node.boundsTop < (screenHeightPx * 0.35f)
        }
    }

    fun findBestContactRow(
        root: NodeSnapshot,
        contactName: String,
        screenHeightPx: Int
    ): NodeSnapshot? {
        val query = contactName.trim().lowercase(Locale.ROOT)
        if (query.isEmpty()) return null

        val searchInputId = findSearchInput(root, screenHeightPx)?.id

        // Tier 1: Direct contact row name TextView nodes (outside search header)
        val all = flatten(root).filter {
            it.isVisibleToUser &&
                it.id != searchInputId &&
                it.boundsTop > (screenHeightPx * 0.12f)
        }

        val idCandidates = all.filter { it.viewIdResourceName in CONTACT_ROW_TEXT_IDS }
        pickBestTextMatch(idCandidates, query)?.let { return it }

        // Tier 2: Clickable container rows whose subtree contains matching contact text
        val clickableRows = collectClickableListRows(root, searchInputId, screenHeightPx)
        var bestRow: NodeSnapshot? = null
        var bestScore = Int.MIN_VALUE

        for (row in clickableRows) {
            val subTexts = flatten(row)
                .filter { it.id != searchInputId }
                .mapNotNull { it.text?.trim()?.takeIf { t -> t.isNotEmpty() } }
            for (t in subTexts) {
                val score = scoreMatch(t.lowercase(Locale.ROOT), query)
                if (score > bestScore) {
                    bestScore = score
                    bestRow = row
                }
            }
        }
        return if (bestScore > 0) bestRow else null
    }

    fun findMessageInput(root: NodeSnapshot, screenHeightPx: Int): NodeSnapshot? {
        val all = flatten(root).filter { it.isVisibleToUser && it.isEnabled }

        // Tier 1: WhatsApp compose box resource ID
        all.firstOrNull { it.viewIdResourceName in MESSAGE_INPUT_IDS }?.let { return it }

        // Tier 2: Editable EditText in bottom half with message hint or any bottom EditText
        val bottomEditTexts = all.filter { node ->
            node.isEditable &&
                node.className.orEmpty().contains("EditText", ignoreCase = true) &&
                node.boundsBottom > (screenHeightPx * 0.50f)
        }
        bottomEditTexts.firstOrNull { node ->
            val hint = node.hintText.orEmpty().lowercase(Locale.ROOT)
            hint.contains("message") || hint.contains("type") || hint.contains("বার্তা")
        }?.let { return it }

        return bottomEditTexts.maxByOrNull { it.boundsBottom }
    }

    fun findSendButton(root: NodeSnapshot, screenHeightPx: Int): NodeSnapshot? {
        val all = flatten(root).filter {
            it.isVisibleToUser &&
                it.isEnabled &&
                it.viewIdResourceName !in VOICE_NOTE_IDS
        }

        // Tier 1: Explicit Send button ID
        all.firstOrNull { it.viewIdResourceName in SEND_BUTTON_IDS && it.isClickable }
            ?.let { return it }

        // Tier 2: Clickable ImageButton / View in bottom bar labeled "Send" or "পাঠান"
        val messageBox = findMessageInput(root, screenHeightPx)
        return all.firstOrNull { node ->
            val desc = node.contentDescription.orEmpty().lowercase(Locale.ROOT)
            val txt = node.text.orEmpty().lowercase(Locale.ROOT)
            val isVoiceBtn = desc.contains("voice") || desc.contains("record") || desc.contains("ভয়েস")
            val matchesSend = desc == "send" || desc.contains("send message") ||
                desc == "পাঠান" || txt == "send" || txt == "পাঠান"
            val nearBottom = node.boundsBottom > (screenHeightPx * 0.55f) &&
                (messageBox == null || node.boundsLeft >= messageBox.boundsRight - 40)

            node.isClickable && !isVoiceBtn && matchesSend && nearBottom
        }
    }

    fun findBackButton(root: NodeSnapshot, screenHeightPx: Int): NodeSnapshot? {
        val all = flatten(root).filter { it.isVisibleToUser && it.isEnabled && it.isClickable }
        all.firstOrNull { it.viewIdResourceName in BACK_BUTTON_IDS }?.let { return it }
        return all.firstOrNull { node ->
            val desc = node.contentDescription.orEmpty().lowercase(Locale.ROOT)
            node.boundsTop < (screenHeightPx * 0.22f) &&
                (desc.contains("navigate up") || desc == "back" || desc.contains("ফিরে যান"))
        }
    }

    private fun collectClickableListRows(
        root: NodeSnapshot,
        searchInputId: String?,
        screenHeightPx: Int
    ): List<NodeSnapshot> {
        val rows = mutableListOf<NodeSnapshot>()
        fun walk(node: NodeSnapshot, insideList: Boolean) {
            val isList = node.className.orEmpty().contains("RecyclerView", ignoreCase = true) ||
                node.className.orEmpty().contains("ListView", ignoreCase = true)
            val nowInList = insideList || isList
            if (nowInList && node.isClickable && node.isVisibleToUser &&
                node.id != searchInputId && node.boundsTop > (screenHeightPx * 0.12f)
            ) {
                rows += node
            }
            node.children.forEach { walk(it, nowInList) }
        }
        walk(root, insideList = false)
        return rows
    }

    private fun pickBestTextMatch(candidates: List<NodeSnapshot>, query: String): NodeSnapshot? {
        var best: NodeSnapshot? = null
        var bestScore = Int.MIN_VALUE
        for (node in candidates) {
            val text = node.text?.trim()?.lowercase(Locale.ROOT) ?: continue
            val score = scoreMatch(text, query)
            if (score > bestScore) {
                bestScore = score
                best = node
            }
        }
        return if (bestScore > 0) best else null
    }

    private fun scoreMatch(candidateLower: String, queryLower: String): Int {
        return when {
            candidateLower == queryLower -> 100
            candidateLower.startsWith(queryLower) -> 80
            candidateLower.contains(queryLower) -> 60
            queryLower.contains(candidateLower) && candidateLower.length >= 3 -> 40
            else -> 0
        }
    }

    private fun flatten(root: NodeSnapshot): List<NodeSnapshot> {
        val out = mutableListOf<NodeSnapshot>()
        fun visit(node: NodeSnapshot) {
            out += node
            node.children.forEach { visit(it) }
        }
        visit(root)
        return out
    }

    fun captureTree(
        root: AccessibilityNodeInfo,
        nodeMap: MutableMap<String, AccessibilityNodeInfo>
    ): NodeSnapshot {
        var counter = 0
        fun build(info: AccessibilityNodeInfo): NodeSnapshot {
            val id = "n_${counter++}"
            nodeMap[id] = info
            val rect = Rect()
            info.getBoundsInScreen(rect)
            val childSnapshots = mutableListOf<NodeSnapshot>()
            for (i in 0 until info.childCount) {
                val child = info.getChild(i) ?: continue
                childSnapshots += build(child)
            }
            return NodeSnapshot(
                id = id,
                viewIdResourceName = info.viewIdResourceName,
                className = info.className?.toString(),
                text = info.text?.toString(),
                contentDescription = info.contentDescription?.toString(),
                hintText = info.hintText?.toString(),
                isClickable = info.isClickable,
                isEditable = info.isEditable,
                isEnabled = info.isEnabled,
                isVisibleToUser = info.isVisibleToUser,
                boundsTop = rect.top,
                boundsBottom = rect.bottom,
                boundsLeft = rect.left,
                boundsRight = rect.right,
                children = childSnapshots
            )
        }
        return build(root)
    }
}
