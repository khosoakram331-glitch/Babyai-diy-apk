package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.data.local.ThemeMode
import com.example.ui.BabyAiTab
import com.example.ui.BabyAiViewModel
import com.example.ui.UiEvent
import com.example.ui.components.SensitiveActionDialog
import com.example.ui.screens.BrainStudioScreen
import com.example.ui.screens.ChatHistoryScreen
import com.example.ui.screens.SettingsPrivacyScreen
import com.example.ui.screens.TasksHubScreen
import com.example.ui.screens.VoiceHomeScreen
import com.example.ui.theme.BabyAiTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val vm: BabyAiViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            SideEffect {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            BabyAiTheme(darkTheme = useDarkTheme) {
                BabyAiAppRoot(
                    viewModel = vm,
                    isDarkTheme = useDarkTheme
                )
            }
        }
    }
}

@Composable
private fun BabyAiAppRoot(
    viewModel: BabyAiViewModel,
    isDarkTheme: Boolean
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isAiLoading by viewModel.isAiLoading.collectAsStateWithLifecycle()
    val isUsingCloudVoice by viewModel.isUsingCloudVoice.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val lastFailedQuery by viewModel.lastFailedQuery.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val capturedNotifications by viewModel.capturedNotifications.collectAsStateWithLifecycle()
    val notificationAccessGranted by viewModel.notificationAccessGranted.collectAsStateWithLifecycle()
    val flashlightOn by viewModel.flashlightOn.collectAsStateWithLifecycle()
    val lastPickedFile by viewModel.lastPickedFile.collectAsStateWithLifecycle()
    val calcOutput by viewModel.calcOutput.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val urduVoiceStatus by viewModel.urduVoiceStatus.collectAsStateWithLifecycle()
    val ttsReady by viewModel.ttsReady.collectAsStateWithLifecycle()
    val sttAvailable by viewModel.sttAvailable.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var showMicRationale by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        viewModel.setMicPermissionGranted(granted)
        if (granted) {
            viewModel.toggleMic(hasMicPermission = true)
        } else {
            viewModel.emitMessage("Microphone permission denied. You can still type commands or enable it later in Settings.")
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.handlePickedFile(uri)
        }
    }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.handlePickedLocalModel(uri)
        }
    }

    // Refresh permission & device state on resume, and stop microphone listening when leaving foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasMicPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    viewModel.setMicPermissionGranted(hasMicPermission)
                    viewModel.setAppInForeground(true)
                    viewModel.refreshDeviceState()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.setAppInForeground(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Foreground-only "Hey Baby" wake polling when explicitly enabled
    LaunchedEffect(settings.wakeWordEnabled, settings.continuousVoiceMode, hasMicPermission, voiceState, isAiLoading) {
        if (settings.wakeWordEnabled && !settings.continuousVoiceMode && hasMicPermission && !isAiLoading &&
            voiceState == com.example.core.VoiceState.IDLE &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            delay(2500)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                viewModel.startWakeListeningIfEnabled(hasMicPermission)
            }
        }
    }

    // Handle one-shot events
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                UiEvent.RequestFilePicker -> runCatching {
                    filePickerLauncher.launch(arrayOf("*/*"))
                }.onFailure {
                    viewModel.emitMessage("No file manager available on this device.")
                }
                UiEvent.RequestModelPicker -> runCatching {
                    modelPickerLauncher.launch(arrayOf("*/*"))
                }.onFailure {
                    viewModel.emitMessage("Unable to open document picker for local model.")
                }
                UiEvent.RequestMicPermission -> {
                    showMicRationale = true
                }
            }
        }
    }

    if (showMicRationale) {
        AlertDialog(
            onDismissRequest = { showMicRationale = false },
            title = { Text("Allow Microphone") },
            text = { Text(stringResource(R.string.permission_mic_rationale)) },
            confirmButton = {
                Button(onClick = {
                    showMicRationale = false
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationale = false }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }

    // Return to Voice tab on Back from secondary tabs
    BackHandler(enabled = activeTab != BabyAiTab.VOICE) {
        viewModel.selectTab(BabyAiTab.VOICE)
    }

    val navItems = listOf(
        NavItem(BabyAiTab.VOICE, stringResource(R.string.nav_voice), Icons.Rounded.Mic, Icons.Outlined.MicNone),
        NavItem(BabyAiTab.CHAT, stringResource(R.string.nav_chat), Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
        NavItem(BabyAiTab.BRAIN, stringResource(R.string.nav_brain), Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
        NavItem(BabyAiTab.TASKS, stringResource(R.string.nav_tasks), Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle),
        NavItem(BabyAiTab.SETTINGS, stringResource(R.string.nav_settings), Icons.Rounded.Settings, Icons.Outlined.Settings)
    )

    val latestAssistantMessage = remember(messages) {
        messages.lastOrNull { it.role == "assistant" }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        navItems.forEach { item ->
                            val selected = activeTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        navItems.forEach { item ->
                            val selected = activeTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("rail_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                when (activeTab) {
                    BabyAiTab.VOICE -> VoiceHomeScreen(
                        settings = settings,
                        isOnline = isOnline,
                        isDarkTheme = isDarkTheme,
                        voiceState = voiceState,
                        audioLevel = audioLevel,
                        partialTranscript = partialTranscript,
                        latestAssistantMessage = latestAssistantMessage,
                        streamingReply = streamingReply,
                        isAiLoading = isAiLoading,
                        isUsingCloudVoice = isUsingCloudVoice,
                        aiError = aiError,
                        canRetry = lastFailedQuery != null,
                        onMicClick = { viewModel.toggleMic(hasMicPermission) },
                        onSendText = { viewModel.submitUserInput(it) },
                        onToggleOfflineOnly = { viewModel.toggleOfflineOnlyMode() },
                        onToggleContinuousVoice = {
                            val next = !settings.continuousVoiceMode
                            if (next && !hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                            viewModel.setContinuousVoiceMode(next)
                        },
                        onToggleMute = { viewModel.toggleMute() },
                        onToggleTheme = {
                            viewModel.updateThemeMode(if (isDarkTheme) ThemeMode.LIGHT else ThemeMode.DARK)
                        },
                        onSpeakText = { text, lang -> viewModel.speakMessage(text, lang) },
                        onSaveAsNote = { content ->
                            viewModel.addNote("Baby AI Reply", content, "Assistant")
                        },
                        onOpenChatTab = { viewModel.selectTab(BabyAiTab.CHAT) },
                        onRetryLastQuery = { viewModel.retryLastFailedQuery() },
                        onDismissError = { viewModel.dismissAiError() },
                        onCopyFeedback = { viewModel.emitMessage(it) },
                        modifier = Modifier.weight(1f)
                    )

                    BabyAiTab.CHAT -> ChatHistoryScreen(
                        messages = messages,
                        streamingReply = streamingReply,
                        isAiLoading = isAiLoading,
                        aiError = aiError,
                        canRetry = lastFailedQuery != null,
                        isOnline = isOnline,
                        offlineOnlyMode = settings.offlineOnlyMode,
                        voiceState = voiceState,
                        onSendText = { viewModel.submitUserInput(it) },
                        onMicClick = { viewModel.toggleMic(hasMicPermission) },
                        onToggleOfflineOnly = { viewModel.toggleOfflineOnlyMode() },
                        onSpeakMessage = { text, lang -> viewModel.speakMessage(text, lang) },
                        onSaveAsNote = { content ->
                            viewModel.addNote("Chat Note", content, "Chat")
                        },
                        onRetryLastQuery = { viewModel.retryLastFailedQuery() },
                        onDismissError = { viewModel.dismissAiError() },
                        onRequestClearHistory = { viewModel.requestClearHistory() },
                        onCopyFeedback = { viewModel.emitMessage(it) },
                        modifier = Modifier.weight(1f)
                    )

                    BabyAiTab.BRAIN -> BrainStudioScreen(
                        settings = settings,
                        isOnline = isOnline,
                        memories = memories,
                        calcOutput = calcOutput,
                        onLaunchPrompt = { prompt ->
                            viewModel.submitUserInput(prompt, switchToChat = true)
                        },
                        onEvaluateCalc = { viewModel.evaluateCalculator(it) },
                        onAddMemory = { k, v -> viewModel.addMemory(k, v) },
                        onDeleteMemory = { viewModel.deleteMemory(it) },
                        onToggleOfflineOnly = { viewModel.toggleOfflineOnlyMode() },
                        modifier = Modifier.weight(1f)
                    )

                    BabyAiTab.TASKS -> TasksHubScreen(
                        tasks = tasks,
                        notes = notes,
                        installedApps = installedApps,
                        notifications = capturedNotifications,
                        notificationAccessGranted = notificationAccessGranted,
                        flashlightOn = flashlightOn,
                        lastPickedFile = lastPickedFile,
                        onAddTask = { title, due, isRem -> viewModel.addTask(title, due, isRem) },
                        onToggleTask = { viewModel.toggleTask(it) },
                        onDeleteTask = { viewModel.deleteTask(it) },
                        onAddNote = { title, content -> viewModel.addNote(title, content) },
                        onToggleNotePin = { viewModel.toggleNotePin(it) },
                        onDeleteNote = { viewModel.deleteNote(it) },
                        onLaunchApp = { viewModel.launchApp(it) },
                        onOpenSettingsShortcut = { viewModel.openSettingsShortcut(it) },
                        onToggleFlashlight = { viewModel.toggleFlashlightDirect() },
                        onOpenFilePicker = { viewModel.openFilePicker() },
                        onClearNotifications = { viewModel.clearNotifications() },
                        modifier = Modifier.weight(1f)
                    )

                    BabyAiTab.SETTINGS -> SettingsPrivacyScreen(
                        settings = settings,
                        availableVoices = availableVoices,
                        urduVoiceStatus = urduVoiceStatus,
                        ttsReady = ttsReady,
                        sttAvailable = sttAvailable,
                        micPermissionGranted = hasMicPermission,
                        notificationAccessGranted = notificationAccessGranted,
                        onUpdateUserName = { viewModel.updateUserName(it) },
                        onUpdateLanguageMode = { viewModel.updateLanguageMode(it) },
                        onUpdateThemeMode = { viewModel.updateThemeMode(it) },
                        onUpdateSpeechRate = { viewModel.updateSpeechRate(it) },
                        onUpdateSpeechPitch = { viewModel.updateSpeechPitch(it) },
                        onUpdateTtsVolume = { viewModel.updateTtsVolume(it) },
                        onSelectVoice = { viewModel.updatePreferredVoice(it) },
                        onTestVoice = { viewModel.testSelectedVoice() },
                        onOpenTtsDownload = { viewModel.openTtsDownloadSettings() },
                        onToggleMute = { viewModel.toggleMute() },
                        onSetAutoSpeak = { viewModel.setAutoSpeak(it) },
                        onSetUseNaturalCloudVoice = { viewModel.setUseNaturalCloudVoice(it) },
                        onSetContinuousVoice = { enabled ->
                            if (enabled && !hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                            viewModel.setContinuousVoiceMode(enabled)
                        },
                        onSetWakeWord = { enabled ->
                            if (enabled && !hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                            viewModel.setWakeWordEnabled(enabled)
                        },
                        onSetOfflineOnly = { viewModel.setOfflineOnlyMode(it) },
                        onSetMemoryEnabled = { viewModel.setMemoryEnabled(it) },
                        onSetConfirmSensitive = { viewModel.setConfirmSensitiveActions(it) },
                        onPickLocalModel = { viewModel.openModelPicker() },
                        onClearLocalModel = { viewModel.clearLocalModel() },
                        onRequestMicPermission = {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onOpenSettingsShortcut = { viewModel.openSettingsShortcut(it) },
                        onRequestClearHistory = { viewModel.requestClearHistory() },
                        onRequestClearMemory = { viewModel.requestClearMemory() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    pendingConfirmation?.let { action ->
        SensitiveActionDialog(
            action = action,
            onConfirm = { viewModel.confirmPendingAction() },
            onDismiss = { viewModel.dismissPendingAction() }
        )
    }
}

private data class NavItem(
    val tab: BabyAiTab,
    val label: String,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector
)
