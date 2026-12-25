package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ReplyLanguage
import com.example.data.ReplyTone
import com.example.data.UserConfig
import com.example.services.MayaOverlayService
import com.example.services.MayaServiceHub
import com.example.ui.GenerationUiState
import com.example.ui.MayaViewModel
import com.example.ui.components.MayaLiveStatusBanner
import com.example.ui.components.StatusBadge
import java.io.InputStream

@Composable
fun StudioScreen(
    config: UserConfig,
    viewModel: MayaViewModel,
) {
    val context = LocalContext.current
    val runtimeStatus by MayaServiceHub.runtimeStatus.collectAsStateWithLifecycle()
    val statusDetail by MayaServiceHub.statusDetail.collectAsStateWithLifecycle()
    val capturedEvent by MayaServiceHub.lastCapturedEvent.collectAsStateWithLifecycle()
    val capturedScreenshot by MayaServiceHub.latestScreenshot.collectAsStateWithLifecycle()
    val cooldownLeft by viewModel.cooldownRemainingSec.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val pendingCount by MayaServiceHub.pendingApprovalCount.collectAsStateWithLifecycle()

    var contactName by rememberSaveable { mutableStateOf("") }
    var sourceApp by rememberSaveable { mutableStateOf("WhatsApp") }
    var messageInput by rememberSaveable { mutableStateOf("") }
    var selectedLanguage by rememberSaveable(config.preferredLanguage) {
        mutableStateOf(config.languageEnum)
    }
    var selectedTone by rememberSaveable(config.tone) {
        mutableStateOf(config.toneEnum)
    }
    var showCaptureConsentDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            decodeSampledBitmap(context, uri)?.let { bmp ->
                MayaServiceHub.setCapturedScreenshot(bmp)
                Toast.makeText(context, "Screenshot attached for Gemini analysis", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            MayaOverlayService.captureScreen(context, result.resultCode, result.data!!)
            Toast.makeText(context, "Capturing screen frame…", Toast.LENGTH_SHORT).show()
        }
    }

    if (showCaptureConsentDialog) {
        AlertDialog(
            onDismissRequest = { showCaptureConsentDialog = false },
            title = { Text("Screen Capture Consent") },
            text = {
                Text(
                    "Maya captures a single screenshot frame only when you tap Capture. " +
                        "The frame stays in memory for multimodal reply drafting and is never saved to disk."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCaptureConsentDialog = false
                        viewModel.setConsents(screenshot = true)
                        val mgr = context.getSystemService(MediaProjectionManager::class.java)
                        projectionLauncher.launch(mgr.createScreenCaptureIntent())
                    },
                    modifier = Modifier.testTag("confirm_screen_capture_button"),
                ) {
                    Text("Allow & Capture")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCaptureConsentDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Maya Studio",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (pendingCount > 0) {
                            StatusBadge(
                                text = "$pendingCount pending",
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Text(
                        text = "Analyze chats or screenshots and draft human-sounding replies.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                MayaLiveStatusBanner(
                    status = runtimeStatus,
                    detail = statusDetail,
                    killSwitchActive = config.killSwitchActive,
                    cooldownSecondsLeft = cooldownLeft,
                    onToggleKillSwitch = viewModel::toggleKillSwitch,
                )
            }

            if (capturedEvent != null) {
                item {
                    val event = capturedEvent!!
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${event.sourceApp} • ${event.contactName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    text = event.threadPreview.ifBlank { event.messageText },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = {
                                    contactName = event.contactName
                                    sourceApp = event.sourceApp
                                    messageInput = event.messageText
                                    MayaServiceHub.clearCapturedEvent()
                                },
                                modifier = Modifier.testTag("load_captured_context_button"),
                            ) {
                                Text("Load")
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Screen or Message Context",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = contactName,
                                onValueChange = { contactName = it.take(80) },
                                label = { Text("Contact / Sender") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("contact_name_input"),
                            )
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("WhatsApp", "WhatsApp Business", "Screen Capture", "Manual Studio").forEach { app ->
                                FilterChip(
                                    selected = sourceApp == app,
                                    onClick = { sourceApp = app },
                                    label = { Text(app) },
                                    modifier = Modifier.testTag("source_chip_${app.lowercase().replace(" ", "_")}"),
                                )
                            }
                        }

                        OutlinedTextField(
                            value = messageInput,
                            onValueChange = { messageInput = it.take(2000) },
                            label = { Text("Incoming message or chat thread") },
                            placeholder = { Text("e.g., Bhai aaj sham 7 baje dinner ka plan banayein?") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("incoming_message_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("attach_screenshot_button"),
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pick Photo", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (config.screenshotConsentGranted) {
                                        val mgr = context.getSystemService(MediaProjectionManager::class.java)
                                        projectionLauncher.launch(mgr.createScreenCaptureIntent())
                                    } else {
                                        showCaptureConsentDialog = true
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("capture_screen_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.ScreenshotMonitor,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Capture Screen", maxLines = 1)
                            }
                        }

                        AnimatedVisibility(visible = capturedScreenshot != null) {
                            capturedScreenshot?.let { bmp ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Attached screenshot for multimodal analysis",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp),
                                    ) {
                                        Text(
                                            text = "In-memory screenshot ready",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { MayaServiceHub.clearCapturedScreenshot() },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .testTag("clear_screenshot_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove screenshot",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "Reply Language",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReplyLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = selectedLanguage == lang,
                                    onClick = {
                                        selectedLanguage = lang
                                        viewModel.setPreferredLanguage(lang)
                                    },
                                    label = { Text(lang.label) },
                                    modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}"),
                                )
                            }
                        }

                        Text(
                            text = "Tone",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReplyTone.entries.forEach { tone ->
                                FilterChip(
                                    selected = selectedTone == tone,
                                    onClick = {
                                        selectedTone = tone
                                        viewModel.setTone(tone)
                                    },
                                    label = { Text(tone.label) },
                                    modifier = Modifier.testTag("tone_chip_${tone.name.lowercase()}"),
                                )
                            }
                        }

                        Button(
                            onClick = {
                                viewModel.generateSmartReplies(
                                    contactName = contactName,
                                    sourceApp = sourceApp,
                                    incomingMessage = messageInput,
                                    language = selectedLanguage,
                                    tone = selectedTone,
                                    screenshot = capturedScreenshot,
                                )
                            },
                            enabled = generationState !is GenerationUiState.Generating && !config.killSwitchActive,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("generate_replies_button"),
                        ) {
                            if (generationState is GenerationUiState.Generating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Drafting (${(generationState as GenerationUiState.Generating).streamedChars} chars)…",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (config.killSwitchActive) "Kill Switch Active" else "Generate Maya Replies",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            when (val state = generationState) {
                is GenerationUiState.Error -> item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Could not generate replies",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                is GenerationUiState.Ready -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Suggested Replies",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusBadge(
                                            text = state.bundle.detectedLanguage.label,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                        StatusBadge(
                                            text = "${(state.bundle.confidence * 100).toInt()}%",
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }

                                if (state.bundle.summary.isNotBlank()) {
                                    Text(
                                        text = state.bundle.summary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                state.bundle.replies.forEachIndexed { index, reply ->
                                    ReplySuggestionCard(
                                        index = index,
                                        reply = reply,
                                        onCopy = {
                                            copyToClipboard(context, reply)
                                            Toast.makeText(context, "Copied reply", Toast.LENGTH_SHORT).show()
                                        },
                                        onInsertWhatsApp = {
                                            viewModel.approveOrSendReply(
                                                logId = state.logId,
                                                replyText = reply,
                                                markSent = false,
                                                insertIntoWhatsApp = true,
                                            )
                                        },
                                        onMarkSent = {
                                            copyToClipboard(context, reply)
                                            viewModel.approveOrSendReply(
                                                logId = state.logId,
                                                replyText = reply,
                                                markSent = true,
                                                insertIntoWhatsApp = false,
                                            )
                                        },
                                        onShare = {
                                            shareText(context, reply)
                                        },
                                    )
                                }

                                Text(
                                    text = "Model: ${state.bundle.modelUsed} • ${state.bundle.reasoning}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                else -> Unit
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ReplySuggestionCard(
    index: Int,
    reply: String,
    onCopy: () -> Unit,
    onInsertWhatsApp: () -> Unit,
    onMarkSent: () -> Unit,
    onShare: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (index == 0) 1.dp else 0.5.dp,
            color = if (index == 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusBadge(
                    text = if (index == 0) "Best match" else "Option ${index + 1}",
                    color = if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                )
            }
            Text(
                text = reply,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("copy_reply_button_$index"),
                    ) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy reply",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onInsertWhatsApp,
                        modifier = Modifier.testTag("insert_reply_button_$index"),
                    ) {
                        Icon(
                            Icons.Rounded.Input,
                            contentDescription = "Draft into active WhatsApp chat",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("share_reply_button_$index"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Share reply",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                OutlinedButton(
                    onClick = onMarkSent,
                    modifier = Modifier.testTag("approve_send_reply_button_$index"),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Approve & Send")
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText("Maya Reply", text))
}

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Send Maya reply"))
}

private fun decodeSampledBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        val stream: InputStream = context.contentResolver.openInputStream(uri) ?: return null
        stream.use { input ->
            BitmapFactory.decodeStream(input)
        }
    } catch (_: Exception) {
        null
    }
}
