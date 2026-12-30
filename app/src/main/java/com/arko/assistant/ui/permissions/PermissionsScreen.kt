package com.arko.assistant.ui.permissions

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arko.assistant.data.model.PermissionStatusSnapshot
import com.arko.assistant.ui.theme.ArkoColors

@Composable
fun PermissionsScreen(
    permissions: PermissionStatusSnapshot,
    hasApiKey: Boolean,
    isUsingBuildConfigKey: Boolean,
    onSaveApiKey: (String) -> Unit,
    onRequestMicrophone: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRefresh: () -> Unit,
    onContinueToHud: () -> Unit
) {
    val progress = permissions.grantedCount / 4f
    var keyDraft by remember { mutableStateOf("") }
    val hasValidKeyOrDraft = hasApiKey || keyDraft.trim().length >= 16
    val canContinue = permissions.canStartVoiceSession && hasValidKeyOrDraft

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF070B18), ArkoColors.DeepObsidian)
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SYSTEM ONBOARDING",
                    color = ArkoColors.CyanPlasma,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
                Text(
                    text = "Arko AI Permissions",
                    color = ArkoColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh status",
                    tint = ArkoColors.CyanPlasma
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Grant these capabilities so Arko can listen across apps, float its HUD bubble, and automate Android actions in Bangla & English.",
            color = ArkoColors.TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${permissions.grantedCount} of 4 subsystems ready",
                color = if (permissions.allCoreGranted) ArkoColors.EmeraldPulse else ArkoColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${(progress * 100).toInt()}%",
                color = ArkoColors.CyanPlasma,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(6.dp)),
            color = if (permissions.allCoreGranted) ArkoColors.EmeraldPulse else ArkoColors.CyanPlasma,
            trackColor = ArkoColors.HudCard
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ApiKeySetupCard(
                    hasApiKey = hasApiKey,
                    isUsingBuildConfigKey = isUsingBuildConfigKey,
                    keyDraft = keyDraft,
                    onKeyDraftChange = { keyDraft = it },
                    onSave = {
                        if (keyDraft.isNotBlank()) {
                            onSaveApiKey(keyDraft)
                            keyDraft = ""
                        }
                    }
                )
            }
            item {
                PermissionCard(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone (Required)",
                    subtitle = "Captures 16 kHz real-time Bangla & English speech via foreground microphone service.",
                    granted = permissions.microphoneGranted,
                    actionLabel = "Allow Mic",
                    onClick = onRequestMicrophone
                )
            }
            item {
                PermissionCard(
                    icon = Icons.Rounded.Layers,
                    title = "Floating HUD Overlay",
                    subtitle = "Displays the glowing AI bubble over other apps with tap-to-stop & return controls.",
                    granted = permissions.overlayGranted,
                    actionLabel = "Allow Overlay",
                    onClick = onOpenOverlaySettings
                )
            }
            item {
                PermissionCard(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = "Accessibility Service",
                    subtitle = "Powers Home navigation, screenshots, and WhatsApp automation. On Android 13+, tap App Info -> ⋮ -> Allow restricted settings first.",
                    granted = permissions.accessibilityGranted,
                    actionLabel = "Enable Service",
                    onClick = onOpenAccessibilitySettings,
                    secondaryActionLabel = "App Info",
                    onSecondaryClick = onOpenAppDetails
                )
            }
            item {
                val notifSub = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    "Keeps the active Arko voice session notification visible while multitasking."
                } else {
                    "Automatically enabled on Android versions below 13."
                }
                PermissionCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Notifications",
                    subtitle = notifSub,
                    granted = permissions.notificationsGranted,
                    actionLabel = "Allow Alerts",
                    onClick = onRequestNotifications
                )
            }
        }

        Button(
            onClick = {
                if (keyDraft.trim().length >= 16) {
                    onSaveApiKey(keyDraft)
                    keyDraft = ""
                }
                onContinueToHud()
            },
            enabled = canContinue,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (permissions.allCoreGranted) ArkoColors.EmeraldPulse else ArkoColors.CyanPlasma,
                contentColor = Color(0xFF040812),
                disabledContainerColor = ArkoColors.HudCardElevated,
                disabledContentColor = ArkoColors.TextMuted
            )
        ) {
            Text(
                text = when {
                    !hasValidKeyOrDraft -> "Paste Gemini API Key Above"
                    !permissions.canStartVoiceSession -> "Grant Microphone to Continue"
                    else -> "Launch Arko HUD"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.size(8.dp))
            Icon(
                imageVector = Icons.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ApiKeySetupCard(
    hasApiKey: Boolean,
    isUsingBuildConfigKey: Boolean,
    keyDraft: String,
    onKeyDraftChange: (String) -> Unit,
    onSave: () -> Unit
) {
    val borderColor = if (hasApiKey) ArkoColors.EmeraldPulse.copy(alpha = 0.45f) else ArkoColors.AmberTool.copy(alpha = 0.65f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ArkoColors.HudCard)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (hasApiKey) ArkoColors.EmeraldPulse.copy(alpha = 0.16f)
                        else ArkoColors.AmberTool.copy(alpha = 0.16f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = "Gemini API key",
                    tint = if (hasApiKey) ArkoColors.EmeraldPulse else ArkoColors.AmberTool,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Gemini Live API Key",
                    color = ArkoColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = when {
                        isUsingBuildConfigKey -> "Configured via local.properties / BuildConfig."
                        hasApiKey -> "Saved privately on this device. You can replace it below anytime."
                        else -> "Paste your Google AI Studio key (AQ.... or AIzaSy...) to activate Gemini Live."
                    },
                    color = if (hasApiKey) ArkoColors.EmeraldPulse else Color(0xFFFDE68A),
                    fontSize = 12.sp
                )
            }
            if (hasApiKey) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Configured",
                    tint = ArkoColors.EmeraldPulse,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (!isUsingBuildConfigKey) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = onKeyDraftChange,
                    placeholder = {
                        Text(
                            text = if (hasApiKey) "Update Gemini API key" else "Paste AQ.... or AIzaSy... key",
                            color = ArkoColors.TextMuted,
                            fontSize = 12.sp
                        )
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ArkoColors.CyanPlasma,
                        unfocusedBorderColor = ArkoColors.BorderGlow,
                        focusedTextColor = ArkoColors.TextPrimary,
                        unfocusedTextColor = ArkoColors.TextPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onSave,
                    enabled = keyDraft.trim().length >= 16,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Save",
                        color = ArkoColors.CyanPlasma,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null
) {
    val borderColor = if (granted) {
        ArkoColors.EmeraldPulse.copy(alpha = 0.5f)
    } else {
        ArkoColors.BorderGlow
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(ArkoColors.HudCard)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (granted) ArkoColors.EmeraldPulse.copy(alpha = 0.16f)
                    else ArkoColors.CyanPlasma.copy(alpha = 0.14f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (granted) ArkoColors.EmeraldPulse else ArkoColors.CyanPlasma,
                modifier = Modifier.size(22.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = ArkoColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = ArkoColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }

        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Granted",
                tint = ArkoColors.EmeraldPulse,
                modifier = Modifier.size(26.dp)
            )
        } else {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onClick,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = actionLabel,
                        color = ArkoColors.CyanPlasma,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (secondaryActionLabel != null && onSecondaryClick != null) {
                    OutlinedButton(
                        onClick = onSecondaryClick,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = secondaryActionLabel,
                            color = Color(0xFFFDE68A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
