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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.style.TextDirection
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

@OptIn(ExperimentalLayoutApi::class)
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
    isUsingCloudVoice: Boolean,
    aiError: String?,
    canRetry: Boolean,
    onMicClick: () -> Unit,
    onSendText: (String) -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onToggleContinuousVoice: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleTheme: () -> Unit,
    onSpeakText: (String, String) -> Unit,
    onSaveAsNote: (String) -> Unit,
    onOpenChatTab: () -> Unit,
    onRetryLastQuery: () -> Unit,
    onDismissError: () -> Unit,
    onCopyFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    val isUrduUi = settings.languageMode == LanguageMode.URDU || settings.languageMode == LanguageMode.AUTO

    val greeting = when (settings.languageMode) {
        LanguageMode.URDU, LanguageMode.AUTO -> "السلام علیکم، ${settings.userName}"
        LanguageMode.ROMAN_URDU -> "Assalam-o-Alaikum, ${settings.userName}"
        LanguageMode.ENGLISH -> "Hey, ${settings.userName}"
    }

    val statusSubtitle = when (voiceState) {
        VoiceState.LISTENING -> if (partialTranscript.isNotBlank()) {
            "\"$partialTranscript\""
        } else if (isUrduUi) {
            "میں سن رہی ہوں... اردو یا انگلش میں بولیں"
        } else {
            "Listening to you..."
        }
        VoiceState.WAKE_LISTENING -> if (isUrduUi) {
            "\"Hey Baby\" یا \"بے بی\" کہیں"
        } else {
            "Say \"Hey Baby\" anytime (in-app)"
        }
        VoiceState.PROCESSING -> when {
            isAiLoading && isUrduUi -> "سوچ رہی ہوں..."
            isAiLoading -> "Thinking..."
            isUrduUi -> "آپ کی بات سمجھ رہی ہوں..."
            else -> "Processing command..."
        }
        VoiceState.SPEAKING -> when {
            isUsingCloudVoice && isUrduUi -> "قدرتی اردو آواز • روکنے کے لیے مائیک دبائیں"
            isUsingCloudVoice -> "Natural Urdu Voice — tap mic to interrupt"
            isUrduUi -> "آف لائن آواز • روکنے کے لیے مائیک دبائیں"
            else -> "Device Voice — tap mic to interrupt"
        }
        VoiceState.IDLE -> when {
            settings.offlineOnlyMode -> if (isUrduUi) {
                "آف لائن موڈ • لوکل کمانڈز تیار ہیں"
            } else {
                "Offline Mode • Local commands ready"
            }
            isOnline -> if (isUrduUi) {
                "آن لائن AI تیار ہے • اردو گفتگو آن"
            } else {
                "Online AI Ready • Urdu & English active"
            }
            else -> if (isUrduUi) {
                "انٹرنیٹ بند ہے • مکمل AI کے لیے نیٹ آن کریں"
            } else {
                "No Internet • Internet needed for live AI"
            }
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

            // Offline / Online Live Status Pill + Continuous Voice Toggle Chip
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OfflineStatusPill(
                    isOnline = isOnline,
                    offlineOnlyMode = settings.offlineOnlyMode,
                    onClick = onToggleOfflineOnly
                )
                Surface(
                    onClick = onToggleContinuousVoice,
                    shape = RoundedCornerShape(50),
                    color = if (settings.continuousVoiceMode) {
                        AuroraViolet.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (settings.continuousVoiceMode) AuroraViolet else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.testTag("continuous_voice_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (settings.continuousVoiceMode) AuroraViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isUrduUi) {
                                if (settings.continuousVoiceMode) "مسلسل آن" else "مسلسل گفتگو"
                            } else {
                                if (settings.continuousVoiceMode) "Continuous ON" else "Continuous"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (settings.continuousVoiceMode) AuroraViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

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
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.ContentOrLtr),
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

            Spacer(modifier = Modifier.height(10.dp))

            // Actionable Error + Retry Banner
            AnimatedVisibility(visible = !aiError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("home_error_banner")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = aiError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.ContentOrLtr),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissError,
                                modifier = Modifier.testTag("home_dismiss_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (canRetry) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                FilledTonalButton(
                                    onClick = onRetryLastQuery,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier.testTag("home_retry_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isUrduUi) "دوبارہ کوشش کریں" else "Retry")
                                }
                            }
                        }
                    }
                }
            }

            // Latest Response Card
            val displayText = streamingReply?.takeIf { it.isNotBlank() } ?: latestAssistantMessage?.text
            val displaySource = if (!streamingReply.isNullOrBlank()) "online_ai" else latestAssistantMessage?.source ?: "system_info"
            val displayLang = latestAssistantMessage?.languageTag ?: "ur"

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
                            style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.ContentOrLtr),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Command Chips (Natural Pakistani Urdu smart commands)
            val quickChips = remember(isUrduUi) {
                if (isUrduUi) {
                    listOf(
                        QuickChip("اردو موڈ", Icons.Rounded.Translate, "Baby, Urdu mein mujh se baat karo"),
                        QuickChip("سرچ", Icons.Rounded.Search, "Baby, internet par search karo Pakistan weather today"),
                        QuickChip("ایپ بناؤ", Icons.Rounded.Code, "Baby, mere liye aik Android app banao"),
                        QuickChip("کیلکولیٹر", Icons.Rounded.Calculate, "Baby, calculator kholo"),
                        QuickChip("الارم", Icons.Rounded.Alarm, "صبح 7 بجے کا الارم لگاؤ"),
                        QuickChip("کام", Icons.Rounded.TaskAlt, "میرے ٹاسک دکھاؤ"),
                        QuickChip("یادداشت", Icons.Rounded.Psychology, "میرے بارے میں کیا یاد ہے؟"),
                        QuickChip("وقت", Icons.Rounded.Schedule, "ابھی کیا وقت ہوا ہے؟"),
                        QuickChip("سیٹنگز", Icons.Rounded.Settings, "Open Wi-Fi settings"),
                        QuickChip("فائل", Icons.Rounded.FolderOpen, "فائل ڈھونڈو")
                    )
                } else {
                    listOf(
                        QuickChip("Urdu", Icons.Rounded.Translate, "Baby, Urdu mein mujh se baat karo"),
                        QuickChip("Search", Icons.Rounded.Search, "Baby, internet par search karo Pakistan weather today"),
                        QuickChip("App", Icons.Rounded.Code, "Baby, mere liye aik Android app banao"),
                        QuickChip("Calc", Icons.Rounded.Calculate, "Baby, calculator kholo"),
                        QuickChip("Alarm", Icons.Rounded.Alarm, "Set alarm for 7:00 AM"),
                        QuickChip("Tasks", Icons.Rounded.TaskAlt, "Show my tasks"),
                        QuickChip("Memory", Icons.Rounded.Psychology, "What do you remember about me?"),
                        QuickChip("Time", Icons.Rounded.Schedule, "What time is it?"),
                        QuickChip("Settings", Icons.Rounded.Settings, "Open Wi-Fi settings"),
                        QuickChip("Files", Icons.Rounded.FolderOpen, "Find file")
                    )
                }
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
                text = when {
                    micActive && isUrduUi -> "روکنے کے لیے دبائیں"
                    micActive -> "Tap to stop"
                    isUrduUi -> "اردو، رومن اردو یا انگلش میں بولنے کے لیے مائیک دبائیں"
                    else -> "Tap to talk in Urdu, Roman Urdu, or English"
                },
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
                        if (isUrduUi) "اردو یا انگلش میں پیغام لکھیں..." else "Type a command or ask Baby AI...",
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
