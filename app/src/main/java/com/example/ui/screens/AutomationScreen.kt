package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AllowlistRule
import com.example.data.ApprovalMode
import com.example.data.RuleType
import com.example.data.UserConfig
import com.example.services.MayaServiceHub
import com.example.ui.DataUiState
import com.example.ui.MayaViewModel
import com.example.ui.components.StatusBadge
import kotlin.math.roundToInt

@Composable
fun AutomationScreen(
    config: UserConfig,
    viewModel: MayaViewModel,
) {
    val context = LocalContext.current
    val rulesState by viewModel.rulesState.collectAsStateWithLifecycle()
    val cooldownLeft by viewModel.cooldownRemainingSec.collectAsStateWithLifecycle()
    val isAccessibilityActive by MayaServiceHub.isAccessibilityActive.collectAsStateWithLifecycle()
    val isNotificationActive by MayaServiceHub.isNotificationListenerActive.collectAsStateWithLifecycle()
    val isOverlayActive by MayaServiceHub.isOverlayActive.collectAsStateWithLifecycle()

    var showAddRuleDialog by remember { mutableStateOf(false) }
    var sliderCooldown by remember(config.cooldownSeconds) {
        mutableFloatStateOf(config.cooldownSeconds.toFloat().coerceIn(5f, 300f))
    }

    if (showAddRuleDialog) {
        AddRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onSave = { type, value, persona ->
                viewModel.addRule(type, value, persona)
                showAddRuleDialog = false
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "WhatsApp Automation",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Guardrails, allowlists, cooldown timers, and system permissions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Kill Switch & Auto-Reply card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (config.killSwitchActive) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        1.dp,
                        if (config.killSwitchActive) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = if (config.killSwitchActive) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary,
                                )
                                Column {
                                    Text(
                                        text = "Emergency Kill Switch",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (config.killSwitchActive) "All automation & reading stopped"
                                        else "Off — normal guardrails apply",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = config.killSwitchActive,
                                onCheckedChange = viewModel::toggleKillSwitch,
                                modifier = Modifier.testTag("automation_kill_switch"),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Draft / Auto-Reply Mode",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Process incoming WhatsApp messages matching your rules",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = config.autoReplyEnabled,
                                onCheckedChange = viewModel::setAutoReplyEnabled,
                                enabled = !config.killSwitchActive,
                                modifier = Modifier.testTag("auto_reply_switch"),
                            )
                        }
                    }
                }
            }

            // Approval mode card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Approval Workflow",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        ApprovalMode.entries.forEach { mode ->
                            Surface(
                                onClick = { viewModel.setApprovalMode(mode) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (config.approvalModeEnum == mode) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("approval_mode_${mode.name.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    RadioButton(
                                        selected = config.approvalModeEnum == mode,
                                        onClick = { viewModel.setApprovalMode(mode) },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = mode.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Cooldown slider card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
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
                            ) {
                                Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text(
                                    text = "Spam Cooldown Timer",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            StatusBadge(
                                text = "${sliderCooldown.roundToInt()}s",
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Text(
                            text = if (cooldownLeft > 0) "Active cooldown: ${cooldownLeft}s remaining"
                            else "Minimum gap between automated replies",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = sliderCooldown,
                            onValueChange = { sliderCooldown = it },
                            onValueChangeFinished = {
                                viewModel.setCooldownSeconds(sliderCooldown.roundToInt().toLong())
                            },
                            valueRange = 5f..300f,
                            steps = 58,
                            modifier = Modifier.testTag("cooldown_slider"),
                        )
                    }
                }
            }

            // Allowlist rules header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Allowlist Rules",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    TextButton(
                        onClick = { showAddRuleDialog = true },
                        modifier = Modifier.testTag("add_rule_inline_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Rule")
                    }
                }
            }

            when (val state = rulesState) {
                is DataUiState.Loading -> item {
                    Text(
                        text = "Loading rules…",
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
                    if (state.data.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "No allowlist rules yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Add a contact name (e.g., Priya) or keyword (e.g., urgent) to control when Maya activates.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(state.data, key = { it.id }) { rule ->
                            AllowlistRuleCard(
                                rule = rule,
                                onToggle = { enabled -> viewModel.toggleRule(rule.id, enabled) },
                                onDelete = { viewModel.deleteRule(rule.id) },
                            )
                        }
                    }
                }
            }

            // System context permissions
            item {
                Text(
                    text = "System Context Access",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PermissionLinkRow(
                        icon = Icons.Rounded.AccessibilityNew,
                        title = "Accessibility Context Reader",
                        status = if (isAccessibilityActive) "Active" else "Off",
                        isActive = isAccessibilityActive,
                        subtitle = "Scoped strictly to WhatsApp & WhatsApp Business.",
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        testTag = "open_accessibility_settings",
                    )
                    PermissionLinkRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Notification Listener",
                        status = if (isNotificationActive) "Active" else "Off",
                        isActive = isNotificationActive,
                        subtitle = "Reads incoming WhatsApp notification previews.",
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        testTag = "open_notification_listener_settings",
                    )
                    PermissionLinkRow(
                        icon = Icons.Rounded.Layers,
                        title = "Floating Status Overlay",
                        status = if (Settings.canDrawOverlays(context)) {
                            if (isOverlayActive) "Showing" else "Permitted"
                        } else "Off",
                        isActive = Settings.canDrawOverlays(context),
                        subtitle = "Displays Maya's live reading/drafting indicator pill.",
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        },
                        testTag = "open_overlay_settings",
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddRuleDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_rule_fab"),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add allowlist rule")
        }
    }
}

@Composable
private fun AllowlistRuleCard(
    rule: AllowlistRule,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (rule.typeEnum == RuleType.CONTACT) Icons.Rounded.PersonOutline else Icons.Rounded.Key,
                contentDescription = null,
                tint = if (rule.typeEnum == RuleType.CONTACT) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.secondary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = rule.value,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    StatusBadge(
                        text = rule.typeEnum.label,
                        color = if (rule.typeEnum == RuleType.CONTACT) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.secondary,
                    )
                }
                if (rule.customPersona.isNotBlank()) {
                    Text(
                        text = rule.customPersona,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = rule.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("toggle_rule_${rule.id}"),
            )
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_rule_${rule.id}"),
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete rule",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun PermissionLinkRow(
    icon: ImageVector,
    title: String,
    status: String,
    isActive: Boolean,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    StatusBadge(
                        text = status,
                        color = if (isActive) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open system settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun AddRuleDialog(
    onDismiss: () -> Unit,
    onSave: (RuleType, String, String) -> Unit,
) {
    var ruleType by remember { mutableStateOf(RuleType.CONTACT) }
    var value by remember { mutableStateOf("") }
    var persona by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Allowlist Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RuleType.entries.forEach { type ->
                        FilterChip(
                            selected = ruleType == type,
                            onClick = { ruleType = type },
                            label = { Text(type.label) },
                            modifier = Modifier.testTag("dialog_rule_type_${type.name.lowercase()}"),
                        )
                    }
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.take(80) },
                    label = {
                        Text(if (ruleType == RuleType.CONTACT) "Contact Name" else "Trigger Keyword")
                    },
                    placeholder = {
                        Text(if (ruleType == RuleType.CONTACT) "e.g., Priya" else "e.g., meeting")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_rule_value_input"),
                )
                OutlinedTextField(
                    value = persona,
                    onValueChange = { persona = it.take(200) },
                    label = { Text("Custom reply style (optional)") },
                    placeholder = { Text("e.g., Warm Hinglish, keep it short") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_rule_persona_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(ruleType, value, persona) },
                enabled = value.isNotBlank(),
                modifier = Modifier.testTag("dialog_save_rule_button"),
            ) {
                Text("Save Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
