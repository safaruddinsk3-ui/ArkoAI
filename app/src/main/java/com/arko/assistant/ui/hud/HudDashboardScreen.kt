package com.arko.assistant.ui.hud

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arko.assistant.data.model.AssistantStatus
import com.arko.assistant.data.model.DashboardHeadline
import com.arko.assistant.data.model.PermissionStatusSnapshot
import com.arko.assistant.data.model.TaskItem
import com.arko.assistant.data.model.TranscriptEntry
import com.arko.assistant.data.model.TranscriptSpeaker
import com.arko.assistant.data.model.VoiceHudState
import com.arko.assistant.ui.theme.ArkoColors

@Composable
fun HudDashboardScreen(
    hudState: VoiceHudState,
    permissions: PermissionStatusSnapshot,
    tasks: List<TaskItem>,
    headlines: List<DashboardHeadline>,
    hasApiKey: Boolean,
    onToggleSession: () -> Unit,
    onToggleMute: () -> Unit,
    onSendText: (String) -> Unit,
    onRequestBriefing: () -> Unit,
    onAddTask: (title: String, dueLabel: String, category: String, priority: Int) -> Unit,
    onToggleTask: (TaskItem) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onCycleLanguage: () -> Unit,
    onOpenPermissions: () -> Unit,
    onDismissError: () -> Unit
) {
    var draftMessage by remember { mutableStateOf("") }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    val transcriptListState = rememberLazyListState()

    LaunchedEffect(hudState.transcript.size, hudState.transcript.lastOrNull()?.text) {
        if (hudState.transcript.isNotEmpty()) {
            transcriptListState.animateScrollToItem(hudState.transcript.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF070C1B), ArkoColors.DeepObsidian, Color(0xFF04060E))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // HUD Top Bar
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            if (hudState.isSessionActive) ArkoColors.EmeraldPulse
                            else ArkoColors.CyanPlasma
                        )
                )
                Column {
                    Text(
                        text = "ARKO AI",
                        color = ArkoColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = "অর্ক • Bilingual Voice HUD",
                        color = ArkoColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(ArkoColors.HudCard)
                        .border(1.dp, ArkoColors.BorderGlow, RoundedCornerShape(20.dp))
                        .clickable { onCycleLanguage() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = "Language mode",
                        tint = ArkoColors.CyanPlasma,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = hudState.languagePreference.badgeText,
                        color = ArkoColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = onOpenPermissions,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(ArkoColors.HudCard)
                        .border(
                            1.dp,
                            if (permissions.allCoreGranted) ArkoColors.BorderGlow else ArkoColors.AmberTool,
                            CircleShape
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Permissions dashboard",
                        tint = if (permissions.allCoreGranted) ArkoColors.TextSecondary else ArkoColors.AmberTool,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (!hasApiKey || hudState.errorBanner != null) {
            Spacer(modifier = Modifier.height(8.dp))
            val bannerText = hudState.errorBanner
                ?: "No Gemini API key configured. Tap here to open Permissions and paste your key."
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x28F87171))
                    .border(1.dp, ArkoColors.CrimsonAlert.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .clickable {
                        if (!hasApiKey) onOpenPermissions() else onDismissError()
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = ArkoColors.CrimsonAlert,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = bannerText,
                    color = Color(0xFFFECACA),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Animated Voice Orb + Status Readout
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVoiceOrb(
                status = hudState.status,
                userAudioLevel = hudState.userAudioLevel,
                assistantAudioLevel = hudState.assistantAudioLevel,
                isMuted = hudState.isMuted,
                onTap = onToggleSession,
                orbSize = 152.dp
            )

            Text(
                text = if (hudState.activeToolName != null) {
                    "Running: ${hudState.activeToolName}"
                } else {
                    "${hudState.status.labelEn} • ${hudState.status.labelBn}"
                },
                color = ArkoColors.CyanPlasma,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (hudState.recentTools.isNotEmpty()) {
                val latest = hudState.recentTools.first()
                Text(
                    text = "${latest.toolName}: ${latest.summary}",
                    color = if (latest.success) ArkoColors.EmeraldPulse else ArkoColors.AmberTool,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        // Today's Tasks & Headlines Dashboard Strip (Room DB + Briefing)
        TodayDashboardSection(
            tasks = tasks,
            headlines = headlines,
            onAddTaskClick = { showAddTaskDialog = true },
            onRequestBriefing = onRequestBriefing,
            onToggleTask = onToggleTask,
            onDeleteTask = onDeleteTask
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Live Transcript Panel (User vs AI)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(ArkoColors.HudSurface.copy(alpha = 0.85f))
                .border(1.dp, ArkoColors.BorderGlow, RoundedCornerShape(18.dp))
        ) {
            if (hudState.transcript.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Live Bilingual Transcript",
                        color = ArkoColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap Start AI and speak naturally:\n\"হ্যালো অর্ক, কেমন আছো?\" • \"রাহিমকে WhatsApp করো\"\n\"আমার আজকের ব্রিফিং বলো\" • \"Open Maps to Gulshan\"",
                        color = ArkoColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            } else {
                LazyColumn(
                    state = transcriptListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(hudState.transcript, key = { it.id }) { entry ->
                        TranscriptBubble(entry = entry)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Text Command Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draftMessage,
                onValueChange = { draftMessage = it },
                placeholder = {
                    Text(
                        text = "Type Bangla / English command...",
                        color = ArkoColors.TextMuted,
                        fontSize = 13.sp
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draftMessage.isNotBlank()) {
                            onSendText(draftMessage)
                            draftMessage = ""
                        }
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ArkoColors.CyanPlasma,
                    unfocusedBorderColor = ArkoColors.BorderGlow,
                    focusedTextColor = ArkoColors.TextPrimary,
                    unfocusedTextColor = ArkoColors.TextPrimary,
                    focusedContainerColor = ArkoColors.HudCard,
                    unfocusedContainerColor = ArkoColors.HudCard
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    if (draftMessage.isNotBlank()) {
                        onSendText(draftMessage)
                        draftMessage = ""
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ArkoColors.HudCardElevated)
                    .border(1.dp, ArkoColors.CyanPlasma.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Send,
                    contentDescription = "Send text prompt",
                    tint = ArkoColors.CyanPlasma
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom Start/Stop + Mute Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hudState.isSessionActive) {
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (hudState.isMuted) Color(0x33F87171) else ArkoColors.HudCardElevated
                        )
                        .border(
                            1.dp,
                            if (hudState.isMuted) ArkoColors.CrimsonAlert else ArkoColors.BorderGlow,
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Icon(
                        imageVector = if (hudState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (hudState.isMuted) "Unmute microphone" else "Mute microphone",
                        tint = if (hudState.isMuted) ArkoColors.CrimsonAlert else ArkoColors.CyanPlasma
                    )
                }
            }

            Button(
                onClick = onToggleSession,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hudState.isSessionActive) {
                        Color(0xFFDC2626)
                    } else {
                        ArkoColors.CyanPlasma
                    },
                    contentColor = if (hudState.isSessionActive) Color.White else Color(0xFF040812)
                )
            ) {
                Icon(
                    imageVector = if (hudState.isSessionActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        hudState.status == AssistantStatus.CONNECTING -> "Connecting to Gemini Live..."
                        hudState.isSessionActive -> "Stop Arko AI"
                        else -> "Start Arko AI"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }

    if (showAddTaskDialog) {
        AddTaskDialog(
            onDismiss = { showAddTaskDialog = false },
            onSave = { title, due, category, priority ->
                onAddTask(title, due, category, priority)
                showAddTaskDialog = false
            }
        )
    }
}

@Composable
private fun TodayDashboardSection(
    tasks: List<TaskItem>,
    headlines: List<DashboardHeadline>,
    onAddTaskClick: () -> Unit,
    onRequestBriefing: () -> Unit,
    onToggleTask: (TaskItem) -> Unit,
    onDeleteTask: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "TODAY'S TASKS & HEADLINES",
                    color = ArkoColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                )
                Text(
                    text = "${tasks.count { !it.isCompleted }} pending • ${tasks.count { it.isCompleted }} done",
                    color = ArkoColors.EmeraldPulse,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(ArkoColors.HudCard)
                        .border(1.dp, ArkoColors.EmeraldPulse.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable { onRequestBriefing() }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Campaign,
                        contentDescription = "Spoken briefing",
                        tint = ArkoColors.EmeraldPulse,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Briefing",
                        color = ArkoColors.EmeraldPulse,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(ArkoColors.HudCard)
                        .border(1.dp, ArkoColors.CyanPlasma.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable { onAddTaskClick() }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add task",
                        tint = ArkoColors.CyanPlasma,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Task",
                        color = ArkoColors.CyanPlasma,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(tasks, key = { "task_${it.id}" }) { task ->
                Row(
                    modifier = Modifier
                        .width(246.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ArkoColors.HudCard)
                        .border(
                            1.dp,
                            if (task.priority >= 2 && !task.isCompleted) ArkoColors.AmberTool.copy(alpha = 0.45f)
                            else ArkoColors.BorderGlow,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onToggleTask(task) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (task.isCompleted) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = "Toggle completion",
                        tint = if (task.isCompleted) ArkoColors.EmeraldPulse else ArkoColors.CyanPlasma,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = task.title,
                            color = if (task.isCompleted) ArkoColors.TextMuted else ArkoColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${task.category} • ${task.dueLabel}",
                            color = ArkoColors.TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                    IconButton(
                        onClick = { onDeleteTask(task.id) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete task",
                            tint = ArkoColors.TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            items(headlines, key = { it.id }) { headline ->
                Row(
                    modifier = Modifier
                        .width(248.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ArkoColors.HudCardElevated.copy(alpha = 0.72f))
                        .border(1.dp, ArkoColors.CyanPlasma.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(11.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Newspaper,
                        contentDescription = null,
                        tint = ArkoColors.CyanPlasma,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = headline.category,
                            color = ArkoColors.CyanPlasma,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = headline.title,
                            color = ArkoColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = headline.subtitle,
                            color = ArkoColors.TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTaskDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, dueLabel: String, category: String, priority: Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var dueLabel by remember { mutableStateOf("Today") }
    var category by remember { mutableStateOf("Personal") }
    var priority by remember { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ArkoColors.HudCard,
        titleContentColor = ArkoColors.TextPrimary,
        textContentColor = ArkoColors.TextSecondary,
        title = {
            Text(
                text = "Add Task / Reminder",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueLabel,
                    onValueChange = { dueLabel = it },
                    label = { Text("Due time (e.g. Today 8 PM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Low", 1 to "Normal", 2 to "High").forEach { (level, label) ->
                        FilterChip(
                            selected = priority == level,
                            onClick = { priority = level },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ArkoColors.CyanPlasma.copy(alpha = 0.25f),
                                selectedLabelColor = ArkoColors.CyanPlasma
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, dueLabel, category, priority) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ArkoColors.CyanPlasma,
                    contentColor = Color(0xFF040812)
                )
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ArkoColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun TranscriptBubble(entry: TranscriptEntry) {
    val isSystem = entry.speaker == TranscriptSpeaker.SYSTEM

    val alignment = when (entry.speaker) {
        TranscriptSpeaker.USER -> Alignment.End
        TranscriptSpeaker.ASSISTANT, TranscriptSpeaker.SYSTEM -> Alignment.Start
    }

    val bgColor = when (entry.speaker) {
        TranscriptSpeaker.USER -> Color(0xFF132944)
        TranscriptSpeaker.ASSISTANT -> Color(0xFF102826)
        TranscriptSpeaker.SYSTEM -> Color(0xFF1A1F33)
    }

    val borderColor = when (entry.speaker) {
        TranscriptSpeaker.USER -> ArkoColors.CyanPlasma.copy(alpha = 0.45f)
        TranscriptSpeaker.ASSISTANT -> ArkoColors.EmeraldPulse.copy(alpha = 0.45f)
        TranscriptSpeaker.SYSTEM -> ArkoColors.AmberTool.copy(alpha = 0.38f)
    }

    val speakerTag = when (entry.speaker) {
        TranscriptSpeaker.USER -> "YOU"
        TranscriptSpeaker.ASSISTANT -> "ARKO AI"
        TranscriptSpeaker.SYSTEM -> entry.toolBadge?.uppercase() ?: "SYSTEM"
    }

    val tagColor = when (entry.speaker) {
        TranscriptSpeaker.USER -> ArkoColors.CyanPlasma
        TranscriptSpeaker.ASSISTANT -> ArkoColors.EmeraldPulse
        TranscriptSpeaker.SYSTEM -> ArkoColors.AmberTool
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = if (entry.isStreaming) "$speakerTag • live" else speakerTag,
                color = tagColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = entry.text,
                color = if (isSystem) ArkoColors.TextSecondary else ArkoColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}
