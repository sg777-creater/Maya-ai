package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LogStatus
import com.example.data.MayaRuntimeStatus

@Composable
fun MayaLiveStatusBanner(
    status: MayaRuntimeStatus,
    detail: String,
    killSwitchActive: Boolean,
    cooldownSecondsLeft: Int,
    onToggleKillSwitch: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val effectiveStatus = if (killSwitchActive) MayaRuntimeStatus.PAUSED else status
    val accentColor by animateColorAsState(
        targetValue = when (effectiveStatus) {
            MayaRuntimeStatus.READING -> MaterialTheme.colorScheme.tertiary
            MayaRuntimeStatus.DRAFTING -> MaterialTheme.colorScheme.secondary
            MayaRuntimeStatus.WAITING_APPROVAL -> MaterialTheme.colorScheme.primary
            MayaRuntimeStatus.COOLDOWN -> MaterialTheme.colorScheme.secondary
            MayaRuntimeStatus.PAUSED -> MaterialTheme.colorScheme.error
            MayaRuntimeStatus.IDLE -> MaterialTheme.colorScheme.primary
        },
        label = "maya_status_accent"
    )

    val pulse = rememberInfiniteTransition(label = "maya_orb_pulse")
    val orbScale by pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_scale"
    )
    val orbAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_alpha"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        tonalElevation = 2.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(30.dp)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .scale(if (effectiveStatus == MayaRuntimeStatus.PAUSED) 1f else orbScale)
                            .alpha(if (effectiveStatus == MayaRuntimeStatus.PAUSED) 0.25f else orbAlpha)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.35f))
                    )
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = effectiveStatus.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (cooldownSecondsLeft > 0 && !killSwitchActive) {
                            Spacer(Modifier.width(8.dp))
                            StatusBadge(
                                text = "${cooldownSecondsLeft}s",
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Text(
                        text = if (killSwitchActive) "All reading & auto-replies halted" else detail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    onClick = { onToggleKillSwitch(!killSwitchActive) },
                    modifier = Modifier.testTag("kill_switch_banner_button"),
                    shape = RoundedCornerShape(16.dp),
                    color = if (killSwitchActive) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (killSwitchActive) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (killSwitchActive) Icons.Rounded.PlayArrow else Icons.Rounded.PauseCircle,
                            contentDescription = if (killSwitchActive) "Resume Maya" else "Pause Maya",
                            tint = if (killSwitchActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (killSwitchActive) "Resume" else "Pause",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (killSwitchActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun logStatusColor(status: LogStatus): Color = when (status) {
    LogStatus.PENDING_APPROVAL -> MaterialTheme.colorScheme.secondary
    LogStatus.APPROVED -> MaterialTheme.colorScheme.tertiary
    LogStatus.SENT -> MaterialTheme.colorScheme.primary
    LogStatus.DISMISSED -> MaterialTheme.colorScheme.onSurfaceVariant
    LogStatus.BLOCKED_COOLDOWN -> MaterialTheme.colorScheme.error
    LogStatus.DRAFT -> MaterialTheme.colorScheme.tertiary
}
