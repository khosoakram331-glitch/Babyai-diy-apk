package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.VoiceState
import com.example.data.local.BabyAiSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.LanguageMode
import com.example.ui.components.BabyAiOrbAvatar
import com.example.ui.components.OfflineStatusPill
import com.example.ui.components.SourceBadge
import com.example.ui.components.VoiceWaveformBar
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.OfflineTeal
import com.example.ui.theme.SapphireBlue
import com.example.ui.theme.SpeakingRose

@Composable
fun VoiceHomeScreen(
    settings: BabyAiSettings,
    isOnline: Boolean,
    isDarkTheme: Boolean,
    voiceState: VoiceState,
    audioLevel: Float,
    partialTranscript: String,
    latestAssistantMessage: ChatMessageEntity?,
    streamingReply: String?,
    isAiLoading: Boolean,
    onMicClick: () -> Unit,
    onSendText: (String) -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleTheme: () -> Unit,
    onSpeakText: (String, String) -> Unit,
    onSaveAsNote: (String) -> Unit,
    onOpenChatTab: () -> Unit,
    onCopyFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val greeting = when (settings.languageMode) {
        LanguageMode.URDU -> "السلام علیکم، ${settings.userName}"
        LanguageMode.ROMAN_URDU -> "Salam, ${settings.userName}"
        else -> "Hey, ${settings.userName}"
    }

    val statusSubtitle = when (voiceState) {
        VoiceState.LISTENING -> if (partialTranscript.isNotBlank()) "\"$partialTranscript\"" else "Listening to you..."
        VoiceState.WAKE_LISTENING -> "Say \"Hey Baby\" anytime (in-app)"
        VoiceState.PROCESSING -> if (isAiLoading) "Thinking..." else "Processing command..."
        VoiceState.SPEAKING -> "Speaking — tap mic to interrupt"
        VoiceState.IDLE -> when {
            settings.offlineOnlyMode -> "100% Offline Mode • All local tools ready"
            isOnline -> "Hybrid Ready • Offline Tools + Online AI"
            else -> "No Internet • Offline Brain Active"
        }
    }

    val micActive = voiceState == VoiceState.LISTENING ||
        voiceState == VoiceState.SPEAKING ||
        voiceState == VoiceState.WAKE_LISTENING

    val bgBrush = Brush.verticalGradient(
        colors = if (isDarkTheme) {
            listOf(
                AuroraViolet.copy(alpha = 0.22f),
                MaterialTheme.colorScheme.background,
                SapphireBlue.copy(alpha = 0.08f)
            )
        } else {
            listOf(
                AuroraViolet.copy(alpha = 0.12f),
                MaterialTheme.colorScheme.background,
                SapphireBlue.copy(alpha = 0.09f)
            )
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Baby AI",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = stringResource(R.string.cd_theme_toggle),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.testTag("mute_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (settings.isMuted) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = stringResource(R.string.cd_mute_toggle),
                            tint = if (settings.isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Offline / Online Live Status Pill
            OfflineStatusPill(
                isOnline = isOnline,
                offlineOnlyMode = settings.offlineOnlyMode,
                onClick = onToggleOfflineOnly
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Animated AI Orb Avatar
            BabyAiOrbAvatar(
                voiceState = voiceState,
                audioLevel = audioLevel,
                orbSize = 184.dp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = statusSubtitle,
                style = MaterialTheme.typography.titleMedium,
                color = if (voiceState == VoiceState.LISTENING) SapphireBlue else MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Reactive Audio Waveform
            VoiceWaveformBar(
                voiceState = voiceState,
                audioLevel = audioLevel,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Latest Response Card
            val displayText = streamingReply?.takeIf { it.isNotBlank() } ?: latestAssistantMessage?.text
            val displaySource = if (!streamingReply.isNullOrBlank()) "online_ai" else latestAssistantMessage?.source ?: "system_info"
            val displayLang = latestAssistantMessage?.languageTag ?: "en"

            AnimatedVisibility(
                visible = !displayText.isNullOrBlank(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    onClick = onOpenChatTab,
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("latest_reply_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SourceBadge(source = displaySource)
                            Row {
                                IconButton(
                                    onClick = {
                                        displayText?.let { onSpeakText(it, displayLang) }
                                    },
                                    modifier = Modifier.testTag("home_speak_reply_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = stringResource(R.string.cd_speak_message),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        displayText?.let {
                                            clipboard.setText(AnnotatedString(it))
                                            onCopyFeedback("Copied reply")
                                        }
                                    },
                                    modifier = Modifier.testTag("home_copy_reply_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy_message),
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        displayText?.let { onSaveAsNote(it) }
                                    },
                                    modifier = Modifier.testTag("home_save_note_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.NoteAdd,
                                        contentDescription = stringResource(R.string.cd_save_note),
                                        modifier = Modifier.size(18.dp),
                                        tint = OfflineTeal
                                    )
                                }
                            }
                        }
                        Text(
                            text = displayText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Offline Command Chips
            val quickChips = remember {
                listOf(
                    QuickChip("Time", Icons.Rounded.Schedule, "What time is it?"),
                    QuickChip("Calc", Icons.Rounded.Calculate, "Calculate 15% of 2400"),
                    QuickChip("Tasks", Icons.Rounded.TaskAlt, "Show my tasks"),
                    QuickChip("Alarm", Icons.Rounded.Alarm, "Set alarm for 7:00 AM"),
                    QuickChip("Memory", Icons.Rounded.Psychology, "What do you remember about me?"),
                    QuickChip("Settings", Icons.Rounded.Settings, "Open Wi-Fi settings"),
                    QuickChip("Files", Icons.Rounded.FolderOpen, "Find file")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickChips.forEach { chip ->
                    AssistChip(
                        onClick = { onSendText(chip.command) },
                        label = { Text(chip.label, style = MaterialTheme.typography.labelLarge) },
                        leadingIcon = {
                            Icon(
                                imageVector = chip.icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            leadingIconContentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("quick_chip_${chip.label.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Large Glowing Microphone Orb Button
            val micGradient = if (micActive) {
                Brush.linearGradient(listOf(SpeakingRose, AuroraViolet))
            } else {
                Brush.linearGradient(listOf(AuroraViolet, SapphireBlue))
            }

            Surface(
                onClick = onMicClick,
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .size(84.dp)
                    .shadow(elevation = 16.dp, shape = CircleShape, ambientColor = AuroraViolet, spotColor = SapphireBlue)
                    .clip(CircleShape)
                    .background(micGradient)
                    .testTag("primary_mic_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (micActive) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = stringResource(
                            if (micActive) R.string.cd_stop_button else R.string.cd_mic_button
                        ),
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (micActive) "Tap to stop" else "Tap to talk in Urdu, Roman Urdu, or English",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Compact Command Input Bar
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        "Type a command or ask Baby AI...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank()) {
                            onSendText(inputText)
                            inputText = ""
                        }
                    }
                ),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                onSendText(inputText)
                                inputText = ""
                            }
                        },
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier.testTag("home_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_command_input")
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private data class QuickChip(
    val label: String,
    val icon: ImageVector,
    val command: String
)
