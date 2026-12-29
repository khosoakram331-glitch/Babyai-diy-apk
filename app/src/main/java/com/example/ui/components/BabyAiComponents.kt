package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.PendingSensitiveAction
import com.example.core.VoiceState
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.OfflineTeal
import com.example.ui.theme.SapphireBlue
import com.example.ui.theme.SpeakingRose
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun BabyAiOrbAvatar(
    voiceState: VoiceState,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    orbSize: Dp = 196.dp
) {
    val infinite = rememberInfiniteTransition(label = "orb_transition")
    val pulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (voiceState) {
                    VoiceState.LISTENING -> 650
                    VoiceState.SPEAKING -> 550
                    VoiceState.PROCESSING -> 700
                    VoiceState.WAKE_LISTENING -> 1400
                    VoiceState.IDLE -> 2400
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (voiceState == VoiceState.PROCESSING) 2200 else 16000,
                easing = LinearEasing
            )
        ),
        label = "orb_rotation"
    )

    val ringColor by animateColorAsState(
        targetValue = when (voiceState) {
            VoiceState.IDLE -> AuroraViolet.copy(alpha = 0.55f)
            VoiceState.WAKE_LISTENING -> OfflineTeal.copy(alpha = 0.72f)
            VoiceState.LISTENING -> SapphireBlue
            VoiceState.PROCESSING -> AuroraViolet
            VoiceState.SPEAKING -> SpeakingRose
        },
        label = "orb_ring_color"
    )

    val reactiveBoost = when (voiceState) {
        VoiceState.LISTENING -> audioLevel.coerceIn(0f, 1f) * 0.14f
        VoiceState.SPEAKING -> 0.06f
        else -> 0f
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_baby_ai_orb_1798575182534)
    } else {
        null
    }

    val avatarDesc = stringResource(R.string.cd_baby_ai_avatar)

    Box(
        modifier = modifier
            .size(orbSize + 52.dp)
            .semantics { contentDescription = avatarDesc },
        contentAlignment = Alignment.Center
    ) {
        // Soft atmospheric radial aura & rotating halo rings
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .scale(pulse + reactiveBoost)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = 0.32f),
                        AuroraViolet.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            drawCircle(
                color = ringColor.copy(alpha = 0.45f),
                radius = maxR * 0.84f,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            if (voiceState != VoiceState.IDLE) {
                drawCircle(
                    color = SapphireBlue.copy(alpha = 0.30f),
                    radius = maxR * (0.93f + reactiveBoost * 0.3f),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }

        // Orbiting luminous arc for processing/active states
        if (voiceState == VoiceState.PROCESSING || voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING) {
            Canvas(
                modifier = Modifier
                    .size(orbSize + 24.dp)
                    .rotate(rotation)
            ) {
                val stroke = 3.dp.toPx()
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            ringColor,
                            SapphireBlue,
                            Color.Transparent
                        )
                    ),
                    startAngle = 0f,
                    sweepAngle = 220f,
                    useCenter = false,
                    style = Stroke(width = stroke)
                )
            }
        }

        // Generated luminous Baby AI sphere
        Box(
            modifier = Modifier
                .size(orbSize)
                .scale(1f + reactiveBoost * 0.55f)
                .clip(CircleShape)
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(ringColor, SapphireBlue.copy(alpha = 0.65f))
                    ),
                    shape = CircleShape
                )
        ) {
            AsyncImage(
                model = R.drawable.img_baby_ai_orb_1798575182534,
                contentDescription = avatarDesc,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .aspectRatio(1f)
            )
        }
    }
}

@Composable
fun VoiceWaveformBar(
    voiceState: VoiceState,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "wave_transition")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing)
        ),
        label = "wave_phase"
    )

    val startColor = when (voiceState) {
        VoiceState.SPEAKING -> SpeakingRose
        VoiceState.WAKE_LISTENING -> OfflineTeal
        VoiceState.LISTENING -> SapphireBlue
        else -> AuroraViolet
    }
    val endColor = when (voiceState) {
        VoiceState.SPEAKING -> AuroraViolet
        VoiceState.WAKE_LISTENING -> SapphireBlue
        else -> SapphireBlue
    }

    val barCount = 24
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
    ) {
        val w = size.width
        val h = size.height
        val slot = w / barCount
        val barWidth = (slot * 0.52f).coerceAtLeast(3.dp.toPx())
        val midY = h / 2f

        for (i in 0 until barCount) {
            val norm = i.toFloat() / (barCount - 1)
            val envelope = sin(norm * PI).toFloat().coerceAtLeast(0.18f)
            val amp = when (voiceState) {
                VoiceState.LISTENING -> {
                    val live = audioLevel.coerceIn(0.12f, 1f)
                    val osc = abs(sin(phase * 1.4f + i * 0.55f))
                    (0.18f + live * 0.82f * osc) * envelope
                }
                VoiceState.SPEAKING -> {
                    val osc = abs(sin(phase * 1.6f + i * 0.48f))
                    (0.24f + 0.72f * osc) * envelope
                }
                VoiceState.PROCESSING -> {
                    val osc = abs(sin(phase + i * 0.38f))
                    (0.16f + 0.45f * osc) * envelope
                }
                VoiceState.WAKE_LISTENING -> {
                    val osc = abs(sin(phase * 0.6f + i * 0.35f))
                    (0.14f + 0.25f * osc) * envelope
                }
                VoiceState.IDLE -> {
                    val osc = abs(sin(phase * 0.4f + i * 0.28f))
                    (0.10f + 0.14f * osc) * envelope
                }
            }
            val barH = (h * amp).coerceIn(4.dp.toPx(), h)
            val x = i * slot + (slot - barWidth) / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(startColor, endColor)),
                topLeft = Offset(x, midY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun OfflineStatusPill(
    isOnline: Boolean,
    offlineOnlyMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeOnlineAi = isOnline && !offlineOnlyMode
    val tint = when {
        offlineOnlyMode -> OfflineTeal
        activeOnlineAi -> SapphireBlue
        else -> AmberNotice
    }
    val label = when {
        offlineOnlyMode -> stringResource(R.string.status_offline_only)
        activeOnlineAi -> stringResource(R.string.status_online_ai)
        else -> stringResource(R.string.status_no_internet)
    }
    val icon = if (activeOnlineAi) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff
    val pillDesc = stringResource(R.string.cd_offline_status)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = modifier
            .testTag("offline_status_pill")
            .semantics { contentDescription = "$pillDesc: $label" }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(tint)
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SourceBadge(
    source: String,
    modifier: Modifier = Modifier
) {
    val (label, icon, tint) = when (source) {
        "online_ai" -> Triple("Online AI", Icons.Rounded.AutoAwesome, SapphireBlue)
        "offline_brain" -> Triple("Offline Brain", Icons.Rounded.Psychology, OfflineTeal)
        "offline_calc" -> Triple("Offline Calc", Icons.Rounded.Calculate, OfflineTeal)
        "offline_memory" -> Triple("Local Memory", Icons.Rounded.Psychology, AuroraViolet)
        "system_info" -> Triple("Status", Icons.Rounded.Info, AmberNotice)
        else -> Triple("Offline Cmd", Icons.Rounded.OfflineBolt, OfflineTeal)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint
        )
    }
}

@Composable
fun SensitiveActionDialog(
    action: PendingSensitiveAction,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = action.title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = action.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_sensitive_action_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_sensitive_action_button")
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}
