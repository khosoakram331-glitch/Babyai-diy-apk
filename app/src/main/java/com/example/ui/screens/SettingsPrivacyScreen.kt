package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pending
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.SettingsShortcut
import com.example.core.UrduVoiceStatus
import com.example.core.VoiceOption
import com.example.data.local.BabyAiSettings
import com.example.data.local.LanguageMode
import com.example.data.local.ThemeMode
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.OfflineTeal
import com.example.ui.theme.SapphireBlue
import java.util.Locale

@Composable
fun SettingsPrivacyScreen(
    settings: BabyAiSettings,
    availableVoices: List<VoiceOption>,
    urduVoiceStatus: UrduVoiceStatus,
    ttsReady: Boolean,
    sttAvailable: Boolean,
    micPermissionGranted: Boolean,
    notificationAccessGranted: Boolean,
    onUpdateUserName: (String) -> Unit,
    onUpdateLanguageMode: (LanguageMode) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdateSpeechRate: (Float) -> Unit,
    onUpdateSpeechPitch: (Float) -> Unit,
    onUpdateTtsVolume: (Float) -> Unit,
    onSelectVoice: (String) -> Unit,
    onTestVoice: () -> Unit,
    onOpenTtsDownload: () -> Unit,
    onToggleMute: () -> Unit,
    onSetAutoSpeak: (Boolean) -> Unit,
    onSetUseNaturalCloudVoice: (Boolean) -> Unit,
    onSetContinuousVoice: (Boolean) -> Unit,
    onSetWakeWord: (Boolean) -> Unit,
    onSetOfflineOnly: (Boolean) -> Unit,
    onSetMemoryEnabled: (Boolean) -> Unit,
    onSetConfirmSensitive: (Boolean) -> Unit,
    onPickLocalModel: () -> Unit,
    onClearLocalModel: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenSettingsShortcut: (SettingsShortcut) -> Unit,
    onRequestClearHistory: () -> Unit,
    onRequestClearMemory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }

    val selectedVoiceLabel = remember(settings.preferredVoiceName, availableVoices) {
        if (settings.preferredVoiceName.isBlank()) {
            "Auto (Best Offline Female / Urdu)"
        } else {
            availableVoices.firstOrNull { it.name == settings.preferredVoiceName }?.displayLabel
                ?: settings.preferredVoiceName
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "Settings & Privacy",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Baby AI • Version 2.1 • Created by Rehman Khosa",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 1. Profile & Language
            SettingsSectionCard(title = "Profile & Language", icon = Icons.Rounded.Person) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Your Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_name_input")
                    )
                    Button(
                        onClick = { onUpdateUserName(nameDraft) },
                        enabled = nameDraft.isNotBlank() && nameDraft != settings.userName,
                        modifier = Modifier.testTag("settings_save_name_button")
                    ) {
                        Text("Save")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Preferred Language", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LanguageMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = settings.languageMode == mode,
                            onClick = { onUpdateLanguageMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = LanguageMode.entries.size
                            ),
                            modifier = Modifier.testTag("lang_option_${mode.name.lowercase()}")
                        ) {
                            Text(mode.shortLabel)
                        }
                    }
                }
            }

            // 2. Appearance
            SettingsSectionCard(title = "Appearance", icon = Icons.Rounded.Palette) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = ThemeMode.entries.size
                            ),
                            modifier = Modifier.testTag("theme_option_${mode.name.lowercase()}")
                        ) {
                            Text(mode.label)
                        }
                    }
                }
            }

            // 3. Voice & Speech Lab
            SettingsSectionCard(title = "Voice & Speech", icon = Icons.Rounded.RecordVoiceOver) {
                Text(
                    text = "Voice: $selectedVoiceLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { voiceMenuExpanded = true },
                            enabled = availableVoices.isNotEmpty(),
                            modifier = Modifier.testTag("choose_voice_button")
                        ) {
                            Text(if (availableVoices.isEmpty()) "No voices found" else "Select Voice")
                        }
                        Button(
                            onClick = onTestVoice,
                            enabled = ttsReady,
                            modifier = Modifier.testTag("test_voice_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test")
                        }
                    }
                    DropdownMenu(
                        expanded = voiceMenuExpanded,
                        onDismissRequest = { voiceMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Auto (Best Offline Female / Urdu)") },
                            onClick = {
                                onSelectVoice("")
                                voiceMenuExpanded = false
                            }
                        )
                        availableVoices.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.displayLabel) },
                                onClick = {
                                    onSelectVoice(option.name)
                                    voiceMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                val urduTint = when (urduVoiceStatus) {
                    UrduVoiceStatus.OFFLINE_READY -> OfflineTeal
                    UrduVoiceStatus.ONLINE_ONLY -> SapphireBlue
                    UrduVoiceStatus.HINDI_FALLBACK, UrduVoiceStatus.CHECKING -> AmberNotice
                    UrduVoiceStatus.MISSING -> MaterialTheme.colorScheme.error
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = urduTint.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, urduTint.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = urduVoiceStatus.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = urduTint,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = urduVoiceStatus.urduLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = onOpenTtsDownload,
                    modifier = Modifier.testTag("download_tts_pack_button")
                ) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download Offline Urdu / English Voice Pack")
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text(
                    "Speaking Speed: ${String.format(Locale.US, "%.2fx", settings.speechRate)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.speechRate,
                    onValueChange = onUpdateSpeechRate,
                    valueRange = 0.6f..1.6f,
                    modifier = Modifier.testTag("speech_rate_slider")
                )

                Text(
                    "Voice Pitch: ${String.format(Locale.US, "%.2f", settings.speechPitch)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.speechPitch,
                    onValueChange = onUpdateSpeechPitch,
                    valueRange = 0.8f..1.4f,
                    modifier = Modifier.testTag("speech_pitch_slider")
                )

                Text(
                    "Volume: ${(settings.ttsVolume * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.ttsVolume,
                    onValueChange = onUpdateTtsVolume,
                    valueRange = 0.1f..1.0f,
                    modifier = Modifier.testTag("tts_volume_slider")
                )

                SettingToggleRow(
                    title = "Natural Cloud Female Voice (Pakistani Urdu)",
                    subtitle = "Uses Gemini natural female Urdu voice when online; auto-falls back to offline device TTS",
                    checked = settings.useNaturalCloudVoice,
                    onCheckedChange = onSetUseNaturalCloudVoice
                )
                SettingToggleRow(
                    title = "Continuous Voice Conversation",
                    subtitle = "Re-opens mic after Baby finishes speaking while app is open (stops after 3 silent turns)",
                    checked = settings.continuousVoiceMode,
                    onCheckedChange = onSetContinuousVoice
                )
                SettingToggleRow(
                    title = "Auto-Speak Replies",
                    subtitle = "Automatically speak Baby AI's responses",
                    checked = settings.autoSpeakReplies,
                    onCheckedChange = onSetAutoSpeak
                )
                SettingToggleRow(
                    title = "Mute Voice Output",
                    subtitle = "Silence voice playback while keeping chat visible",
                    checked = settings.isMuted,
                    onCheckedChange = { onToggleMute() }
                )
                SettingToggleRow(
                    title = "In-App \"Hey Baby\" Wake Word",
                    subtitle = "Listens only while app is open & screen is on (saves battery on Infinix Hot 40i / Android 13)",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = onSetWakeWord
                )
            }

            // 4. Offline AI Engine & Local Model
            SettingsSectionCard(title = "Offline Mode & Local Model", icon = Icons.Rounded.Memory) {
                SettingToggleRow(
                    title = "Offline-Only Mode",
                    subtitle = "Blocks all internet requests — strictly on-device commands, voice, notes & history",
                    checked = settings.offlineOnlyMode,
                    onCheckedChange = onSetOfflineOnly
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = "Local LLM File (.gguf / .task / .bin)",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = if (settings.localModelName.isNotBlank()) {
                        val sizeMb = settings.localModelSizeBytes / (1024 * 1024)
                        "Selected: ${settings.localModelName} (${if (sizeMb > 0) "$sizeMb MB" else "size unknown"})"
                    } else {
                        "No local model file linked yet. Select a quantized model (e.g., Gemma / Qwen / Llama .gguf) to track it for offline engine integration."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onPickLocalModel,
                        modifier = Modifier.testTag("pick_local_model_button")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Select Model File")
                    }
                    if (settings.localModelName.isNotBlank()) {
                        TextButton(onClick = onClearLocalModel) {
                            Text("Clear")
                        }
                    }
                }
            }

            // 5. Privacy & Permissions
            SettingsSectionCard(title = "Privacy & Safety", icon = Icons.Rounded.Shield) {
                SettingToggleRow(
                    title = "Remember Context Locally",
                    subtitle = "Save useful facts in Room DB on your phone only",
                    checked = settings.memoryEnabled,
                    onCheckedChange = onSetMemoryEnabled
                )
                SettingToggleRow(
                    title = "Confirm Sensitive Actions",
                    subtitle = "Ask before setting alarms, opening apps, toggling flashlight or settings",
                    checked = settings.confirmSensitiveActions,
                    onCheckedChange = onSetConfirmSensitive
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                PermissionStatusRow(
                    title = "Microphone",
                    granted = micPermissionGranted,
                    actionLabel = "Grant",
                    onAction = onRequestMicPermission
                )
                PermissionStatusRow(
                    title = "Speech Recognition Service",
                    granted = sttAvailable,
                    actionLabel = "Settings",
                    onAction = { onOpenSettingsShortcut(SettingsShortcut.TTS) }
                )
                PermissionStatusRow(
                    title = "Notification Access (Optional)",
                    granted = notificationAccessGranted,
                    actionLabel = "Manage",
                    onAction = { onOpenSettingsShortcut(SettingsShortcut.NOTIFICATIONS) }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRequestClearHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_clear_history_button")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear Chat")
                    }
                    OutlinedButton(
                        onClick = onRequestClearMemory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_clear_memory_button")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset Memory")
                    }
                }
            }

            // 6. Honest Feature Status Matrix
            SettingsSectionCard(title = "Honest Feature Status", icon = Icons.Rounded.Info) {
                StatusMatrixRow(
                    label = "Pakistani Urdu AI Brain, Coding & Live Google Search",
                    status = "Active online via Firebase AI Logic + Tool.googleSearch() (requires internet)",
                    color = SapphireBlue,
                    icon = Icons.Rounded.Cloud
                )
                StatusMatrixRow(
                    label = "Realistic Female Urdu Voice + Continuous Foreground Chat",
                    status = "Active — cloud voice online (Aoede ur-PK) with automatic offline device TTS fallback",
                    color = OfflineTeal,
                    icon = Icons.Rounded.CheckCircle
                )
                StatusMatrixRow(
                    label = "Offline Commands, Calculator, Unit Converter, Notes, Tasks & Local Memory",
                    status = "Implemented (works without internet)",
                    color = OfflineTeal,
                    icon = Icons.Rounded.CheckCircle
                )
                StatusMatrixRow(
                    label = "Open Apps, Web Search Intent, Alarms, Timers, Settings, Volume, Flashlight & SAF Files",
                    status = "Implemented",
                    color = OfflineTeal,
                    icon = Icons.Rounded.CheckCircle
                )
                StatusMatrixRow(
                    label = "Opt-In Local Notification Reader",
                    status = "Implemented (user permission)",
                    color = OfflineTeal,
                    icon = Icons.Rounded.CheckCircle
                )
                StatusMatrixRow(
                    label = "Bundled Offline Local LLM (.gguf / MediaPipe Runtime)",
                    status = "Not yet integrated (file picker tracks model only; internet required for full AI)",
                    color = AmberNotice,
                    icon = Icons.Rounded.Pending
                )
                StatusMatrixRow(
                    label = "Always-On Screen-Off DSP \"Hey Baby\" Hotword",
                    status = "In-app foreground only (saves RAM & battery on Infinix Hot 40i)",
                    color = AmberNotice,
                    icon = Icons.Rounded.Mic
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AuroraViolet,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (granted) "Ready / Granted" else "Not enabled",
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) OfflineTeal else AmberNotice
            )
        }
        if (!granted) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun StatusMatrixRow(
    label: String,
    status: String,
    color: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(status, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}
