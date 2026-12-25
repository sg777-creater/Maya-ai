package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.LogStatus
import com.example.data.ReplyLog
import com.example.ui.DataUiState
import com.example.ui.MayaViewModel
import com.example.ui.components.StatusBadge
import com.example.ui.components.logStatusColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    viewModel: MayaViewModel,
) {
    val context = LocalContext.current
    val logsState by viewModel.logsState.collectAsStateWithLifecycle()
    var activeFilter by remember { mutableStateOf<LogStatus?>(null) }
    val avatarPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_maya_avatar_1798213497583)
    } else null

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Reply Logs",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Audit captured contexts, pending approvals, and sent drafts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = activeFilter == null,
                        onClick = { activeFilter = null },
                        label = { Text("All") },
                        modifier = Modifier.testTag("logs_filter_all"),
                    )
                    LogStatus.entries.forEach { status ->
                        FilterChip(
                            selected = activeFilter == status,
                            onClick = { activeFilter = status },
                            label = { Text(status.label) },
                            modifier = Modifier.testTag("logs_filter_${status.name.lowercase()}"),
                        )
                    }
                }
            }

            when (val state = logsState) {
                is DataUiState.Loading -> item {
                    Text(
                        text = "Syncing logs…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is DataUiState.Error -> item {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                is DataUiState.Success -> {
                    val filtered = if (activeFilter == null) state.data
                    else state.data.filter { it.statusEnum == activeFilter }

                    if (filtered.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Surface(shape = CircleShape, modifier = Modifier.size(64.dp)) {
                                        AsyncImage(
                                            model = R.drawable.img_maya_avatar_1798213497583,
                                            contentDescription = "Maya orb",
                                            placeholder = avatarPreview,
                                            error = avatarPreview,
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                    Icon(
                                        Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "No reply logs yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Draft a message in Maya Studio and your synced history will appear here.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { log ->
                            ReplyLogCard(
                                log = log,
                                onCopy = { text ->
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(ClipData.newPlainText("Maya Reply", text))
                                    Toast.makeText(context, "Copied reply", Toast.LENGTH_SHORT).show()
                                },
                                onApprove = {
                                    viewModel.updateLogStatus(
                                        log.id,
                                        log.selectedReply.ifBlank { log.suggestedReplies.firstOrNull().orEmpty() },
                                        LogStatus.SENT
                                    )
                                },
                                onDismiss = {
                                    viewModel.updateLogStatus(log.id, log.selectedReply, LogStatus.DISMISSED)
                                },
                                onDelete = { viewModel.deleteLog(log.id) },
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ReplyLogCard(
    log: ReplyLog,
    onCopy: (String) -> Unit,
    onApprove: () -> Unit,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusColor = logStatusColor(log.statusEnum)
    val timestampText = remember(log.createdAt) {
        val date = log.createdAt?.toDate() ?: Date()
        SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()).format(date)
    }
    val replyToShow = log.selectedReply.ifBlank { log.suggestedReplies.firstOrNull().orEmpty() }
    val isLockedSent = log.statusEnum == LogStatus.SENT

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = log.contactName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (log.hasScreenshot) {
                        Icon(
                            Icons.Rounded.Image,
                            contentDescription = "Includes screenshot analysis",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                StatusBadge(text = log.statusEnum.label, color = statusColor)
            }

            Text(
                text = "${log.sourceApp} • ${log.languageEnum.label} • $timestampText",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "“${log.incomingMessage}”",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp),
                )
            }

            if (replyToShow.isNotBlank()) {
                Text(
                    text = replyToShow,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${log.modelUsed} • ${(log.confidence * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (replyToShow.isNotBlank()) {
                        IconButton(
                            onClick = { onCopy(replyToShow) },
                            modifier = Modifier.testTag("log_copy_${log.id}"),
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "Copy reply",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (!isLockedSent && log.statusEnum == LogStatus.PENDING_APPROVAL) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("log_dismiss_${log.id}"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Skip")
                        }
                        OutlinedButton(
                            onClick = onApprove,
                            modifier = Modifier.testTag("log_send_${log.id}"),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sent")
                        }
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("log_delete_${log.id}"),
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete log",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
