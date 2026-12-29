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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.BabyAiSettings
import com.example.data.local.MemoryFactEntity
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OfflineTeal
import com.example.ui.theme.SapphireBlue

private data class BrainTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val starterPrompt: String
)

@Composable
fun BrainStudioScreen(
    settings: BabyAiSettings,
    isOnline: Boolean,
    memories: List<MemoryFactEntity>,
    calcOutput: String,
    onLaunchPrompt: (String) -> Unit,
    onEvaluateCalc: (String) -> Unit,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onToggleOfflineOnly: () -> Unit,
    modifier: Modifier = Modifier
) {
    var calcInput by remember { mutableStateOf("") }
    var customTopic by remember { mutableStateOf("") }
    var showAddMemory by remember { mutableStateOf(false) }
    var memKey by remember { mutableStateOf("") }
    var memValue by remember { mutableStateOf("") }

    val onlineReady = isOnline && !settings.offlineOnlyMode

    val templates = remember {
        listOf(
            BrainTemplate(
                id = "edu",
                title = "Education & Explain",
                subtitle = "Break down tough concepts simply",
                icon = Icons.Rounded.School,
                accent = SapphireBlue,
                starterPrompt = "Explain quantum computing in simple Roman Urdu with a real-life example."
            ),
            BrainTemplate(
                id = "youtube",
                title = "YouTube Content",
                subtitle = "Hooks, titles, outlines & retention",
                icon = Icons.Rounded.PlayCircle,
                accent = AuroraViolet,
                starterPrompt = "Give me 5 viral YouTube video ideas and strong opening hooks for a tech channel in Pakistan."
            ),
            BrainTemplate(
                id = "editing",
                title = "Video Editing Ideas",
                subtitle = "Transitions, pacing, audio & cuts",
                icon = Icons.Rounded.MovieCreation,
                accent = OfflineTeal,
                starterPrompt = "Suggest a high-retention video editing workflow with pacing, B-roll, and sound design tips for a 6-minute tutorial."
            ),
            BrainTemplate(
                id = "prompts",
                title = "Write AI Prompts",
                subtitle = "Sharp prompts for art, video & text",
                icon = Icons.Rounded.TipsAndUpdates,
                accent = AmberNotice,
                starterPrompt = "Write 3 detailed cinematic prompts for generating an AI tech studio thumbnail."
            ),
            BrainTemplate(
                id = "story",
                title = "Stories & Scripts",
                subtitle = "Urdu or English dialogue & plots",
                icon = Icons.Rounded.AutoStories,
                accent = AuroraViolet,
                starterPrompt = "Write a short inspiring 60-second video script in Roman Urdu about never giving up."
            ),
            BrainTemplate(
                id = "code",
                title = "Generate Code",
                subtitle = "Kotlin, Python, web & debugging",
                icon = Icons.Rounded.Code,
                accent = SapphireBlue,
                starterPrompt = "Write clean Kotlin code for a Jetpack Compose animated gradient button with haptic feedback."
            ),
            BrainTemplate(
                id = "android",
                title = "Android Troubleshoot",
                subtitle = "Fix lag, battery, storage & crashes",
                icon = Icons.Rounded.Android,
                accent = OfflineTeal,
                starterPrompt = "My Android 13 phone battery drains quickly overnight. Give me step-by-step troubleshooting checks."
            )
        )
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "AI Brain & Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Creative workflows, offline calculator & local memory",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Engine Status Banner
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                border = BorderStroke(
                    1.dp,
                    if (onlineReady) SapphireBlue.copy(alpha = 0.45f) else OfflineTeal.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.horizontalGradient(
                            if (onlineReady) {
                                listOf(AuroraViolet.copy(alpha = 0.22f), SapphireBlue.copy(alpha = 0.16f))
                            } else {
                                listOf(OfflineTeal.copy(alpha = 0.16f), AuroraViolet.copy(alpha = 0.10f))
                            }
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (onlineReady) Icons.Rounded.AutoAwesome else Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = if (onlineReady) SapphireBlue else OfflineTeal,
                        modifier = Modifier.size(30.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (onlineReady) "Online AI Boost Ready" else "100% Offline Brain Active",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (onlineReady) {
                                "Uses Firebase AI Logic when online. Switch back to Offline anytime for total privacy."
                            } else {
                                "All studios, calculator, unit converter, scripts, code & Android fixes work offline with zero internet!"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onToggleOfflineOnly,
                        modifier = Modifier.testTag("brain_enable_online_button")
                    ) {
                        Text(if (settings.offlineOnlyMode) "Online" else "Offline")
                    }
                }
            }

            // Custom Topic Input for Offline/Online Generators
            OutlinedTextField(
                value = customTopic,
                onValueChange = { customTopic = it },
                label = { Text("Custom Topic (optional)") },
                placeholder = { Text("e.g. CapCut reels, battery drain, Python...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("brain_topic_input")
            )

            // Prompt & Creative Studio Grid
            Text(
                text = "Assistant Studios",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            templates.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { tpl ->
                        Card(
                            onClick = {
                                val topic = customTopic.trim()
                                val prompt = if (topic.isBlank()) {
                                    tpl.starterPrompt
                                } else {
                                    when (tpl.id) {
                                        "edu" -> "Explain $topic simply"
                                        "youtube" -> "Give me YouTube video ideas and hooks for $topic"
                                        "editing" -> "Video editing ideas and workflow for $topic"
                                        "prompts" -> "Write detailed AI prompts for $topic"
                                        "story" -> "Write a short inspiring script about $topic"
                                        "code" -> "Generate $topic code snippet"
                                        "android" -> "Troubleshoot Android $topic"
                                        else -> topic
                                    }
                                }
                                onLaunchPrompt(prompt)
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            border = BorderStroke(1.dp, tpl.accent.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("brain_card_${tpl.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(tpl.accent.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tpl.icon,
                                        contentDescription = null,
                                        tint = tpl.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = tpl.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tpl.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            // Offline Quick Calculator
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, OfflineTeal.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Calculate,
                            contentDescription = null,
                            tint = OfflineTeal
                        )
                        Text(
                            text = "Offline Calculator",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = calcInput,
                            onValueChange = { calcInput = it },
                            placeholder = { Text("e.g. (125 * 4) + 18^2") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("offline_calc_input")
                        )
                        Button(
                            onClick = { onEvaluateCalc(calcInput) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.testTag("offline_calc_button")
                        ) {
                            Text("Solve")
                        }
                    }
                    if (calcOutput.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = calcOutput,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = OfflineTeal
                        )
                    }
                }
            }

            // Local Memory Bank
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, AuroraViolet.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = AuroraViolet
                            )
                            Column {
                                Text(
                                    text = "Local Memory Bank",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Stored strictly on device (${memories.size} saved)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { showAddMemory = true },
                            modifier = Modifier.testTag("add_memory_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add local memory",
                                tint = AuroraViolet
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (memories.isEmpty()) {
                        Text(
                            text = "No personal context saved yet. Tap + or say \"remember that I edit videos in CapCut\" so Baby AI remembers locally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            memories.forEach { fact ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fact.key,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = AuroraViolet
                                            )
                                            Text(
                                                text = fact.value,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        IconButton(onClick = { onDeleteMemory(fact.id) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = stringResource(R.string.cd_delete_item),
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showAddMemory) {
        AlertDialog(
            onDismissRequest = { showAddMemory = false },
            title = { Text("Add Local Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = memKey,
                        onValueChange = { memKey = it },
                        label = { Text("Topic (e.g. Channel)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = memValue,
                        onValueChange = { memValue = it },
                        label = { Text("What should Baby AI remember?") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddMemory(memKey, memValue)
                        memKey = ""
                        memValue = ""
                        showAddMemory = false
                    },
                    enabled = memKey.isNotBlank() && memValue.isNotBlank()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemory = false }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }
}
