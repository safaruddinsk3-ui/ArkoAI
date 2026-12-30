package com.arko.assistant.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppNodeMatcherTest {

    @Test
    fun `finds search trigger via fallback content description when id changes`() {
        val root = NodeSnapshot(
            id = "root",
            viewIdResourceName = null,
            className = "android.widget.FrameLayout",
            text = null,
            contentDescription = null,
            hintText = null,
            isClickable = false,
            isEditable = false,
            isEnabled = true,
            isVisibleToUser = true,
            boundsTop = 0,
            boundsBottom = 2400,
            boundsLeft = 0,
            boundsRight = 1080,
            children = listOf(
                NodeSnapshot(
                    id = "search_fallback",
                    viewIdResourceName = "com.whatsapp:id/unknown_search",
                    className = "android.widget.ImageButton",
                    text = null,
                    contentDescription = "Search",
                    hintText = null,
                    isClickable = true,
                    isEditable = false,
                    isEnabled = true,
                    isVisibleToUser = true,
                    boundsTop = 100,
                    boundsBottom = 200,
                    boundsLeft = 800,
                    boundsRight = 920
                )
            )
        )

        val found = WhatsAppNodeMatcher.findSearchTrigger(root, screenHeightPx = 2400)
        assertNotNull(found)
        assertEquals("search_fallback", found?.id)
    }

    @Test
    fun `excludes search input and selects exact matching contact row`() {
        val root = NodeSnapshot(
            id = "root",
            viewIdResourceName = null,
            className = "android.widget.LinearLayout",
            text = null,
            contentDescription = null,
            hintText = null,
            isClickable = false,
            isEditable = false,
            isEnabled = true,
            isVisibleToUser = true,
            boundsTop = 0,
            boundsBottom = 2400,
            boundsLeft = 0,
            boundsRight = 1080,
            children = listOf(
                NodeSnapshot(
                    id = "search_box",
                    viewIdResourceName = "com.whatsapp:id/search_src_text",
                    className = "android.widget.EditText",
                    text = "Rahim",
                    contentDescription = null,
                    hintText = "Search...",
                    isClickable = true,
                    isEditable = true,
                    isEnabled = true,
                    isVisibleToUser = true,
                    boundsTop = 90,
                    boundsBottom = 200,
                    boundsLeft = 100,
                    boundsRight = 950
                ),
                NodeSnapshot(
                    id = "list",
                    viewIdResourceName = null,
                    className = "androidx.recyclerview.widget.RecyclerView",
                    text = null,
                    contentDescription = null,
                    hintText = null,
                    isClickable = false,
                    isEditable = false,
                    isEnabled = true,
                    isVisibleToUser = true,
                    boundsTop = 260,
                    boundsBottom = 2200,
                    boundsLeft = 0,
                    boundsRight = 1080,
                    children = listOf(
                        NodeSnapshot(
                            id = "row_partial",
                            viewIdResourceName = null,
                            className = "android.widget.RelativeLayout",
                            text = null,
                            contentDescription = null,
                            hintText = null,
                            isClickable = true,
                            isEditable = false,
                            isEnabled = true,
                            isVisibleToUser = true,
                            boundsTop = 300,
                            boundsBottom = 460,
                            boundsLeft = 0,
                            boundsRight = 1080,
                            children = listOf(
                                NodeSnapshot(
                                    id = "name_1",
                                    viewIdResourceName = "com.whatsapp:id/conversations_row_contact_name",
                                    className = "android.widget.TextView",
                                    text = "Rahim Office",
                                    contentDescription = null,
                                    hintText = null,
                                    isClickable = false,
                                    isEditable = false,
                                    isEnabled = true,
                                    isVisibleToUser = true,
                                    boundsTop = 320,
                                    boundsBottom = 380,
                                    boundsLeft = 160,
                                    boundsRight = 700
                                )
                            )
                        ),
                        NodeSnapshot(
                            id = "row_exact",
                            viewIdResourceName = null,
                            className = "android.widget.RelativeLayout",
                            text = null,
                            contentDescription = null,
                            hintText = null,
                            isClickable = true,
                            isEditable = false,
                            isEnabled = true,
                            isVisibleToUser = true,
                            boundsTop = 470,
                            boundsBottom = 630,
                            boundsLeft = 0,
                            boundsRight = 1080,
                            children = listOf(
                                NodeSnapshot(
                                    id = "name_2",
                                    viewIdResourceName = "com.whatsapp:id/conversations_row_contact_name",
                                    className = "android.widget.TextView",
                                    text = "Rahim",
                                    contentDescription = null,
                                    hintText = null,
                                    isClickable = false,
                                    isEditable = false,
                                    isEnabled = true,
                                    isVisibleToUser = true,
                                    boundsTop = 490,
                                    boundsBottom = 550,
                                    boundsLeft = 160,
                                    boundsRight = 700
                                )
                            )
                        )
                    )
                )
            )
        )

        val match = WhatsAppNodeMatcher.findBestContactRow(root, "Rahim", screenHeightPx = 2400)
        assertNotNull(match)
        assertEquals("name_2", match?.id)
    }

    @Test
    fun `never mistakes voice note mic button for send button`() {
        val root = NodeSnapshot(
            id = "root",
            viewIdResourceName = null,
            className = "android.widget.RelativeLayout",
            text = null,
            contentDescription = null,
            hintText = null,
            isClickable = false,
            isEditable = false,
            isEnabled = true,
            isVisibleToUser = true,
            boundsTop = 0,
            boundsBottom = 2400,
            boundsLeft = 0,
            boundsRight = 1080,
            children = listOf(
                NodeSnapshot(
                    id = "entry",
                    viewIdResourceName = "com.whatsapp:id/entry",
                    className = "android.widget.EditText",
                    text = "",
                    contentDescription = null,
                    hintText = "Message",
                    isClickable = true,
                    isEditable = true,
                    isEnabled = true,
                    isVisibleToUser = true,
                    boundsTop = 2150,
                    boundsBottom = 2280,
                    boundsLeft = 40,
                    boundsRight = 900
                ),
                NodeSnapshot(
                    id = "mic_btn",
                    viewIdResourceName = "com.whatsapp:id/voice_note_btn",
                    className = "android.widget.ImageButton",
                    text = null,
                    contentDescription = "Voice message",
                    hintText = null,
                    isClickable = true,
                    isEditable = false,
                    isEnabled = true,
                    isVisibleToUser = true,
                    boundsTop = 2150,
                    boundsBottom = 2280,
                    boundsLeft = 920,
                    boundsRight = 1040
                )
            )
        )

        assertNull(WhatsAppNodeMatcher.findSendButton(root, screenHeightPx = 2400))
    }
}
