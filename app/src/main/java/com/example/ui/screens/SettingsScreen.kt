package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BuildCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.signOutFromMaya
import com.example.data.ThemeMode
import com.example.data.UserConfig
import com.example.security.SecureKeyStore
import com.example.services.MayaOverlayService
import com.example.services.MayaServiceHub
import com.example.ui.MayaViewModel
import com.example.ui.components.StatusBadge
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    config: UserConfig,
    viewModel: MayaViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val secureStore = remember(context) { SecureKeyStore(context) }
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val isOverlayActive by MayaServiceHub.isOverlayActive.collectAsStateWithLifecycle()

    val currentUser = Firebase.auth.currentUser
    var backupKeyInput by remember { mutableStateOf("") }
    var backupKeyMasked by remember {
        mutableStateOf(secureStore.maskedPreview(SecureKeyStore.KEY_OPTIONAL_BACKUP_KEY))
    }
    var webhookInput by remember { mutableStateOf("") }
    var webhookMasked by remember {
        mutableStateOf(secureStore.maskedPreview(SecureKeyStore.KEY_OPTIONAL_WEBHOOK_TOKEN))
    }

    val avatarPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_maya_avatar_1798213497583)
    } else null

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
                    Text(
                        text = "Settings & Vault",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Firebase sync, encrypted Keystore secrets, overlay, and CI safety.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Firebase Auth Profile card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.size(52.dp),
                        ) {
                            AsyncImage(
                                model = currentUser?.photoUrl ?: R.drawable.img_maya_avatar_1798213497583,
                                contentDescription = "Signed in account avatar",
                                placeholder = avatarPreview,
                                error = avatarPreview,
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName ?: config.displayName.ifBlank { "Maya User" },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = currentUser?.email ?: "Synced with Firebase",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (isOverlayActive) MayaOverlayService.stop(context)
                                signOutFromMaya(credentialManager, scope)
                            },
                            modifier = Modifier.testTag("sign_out_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Sign out")
                        }
                    }
                }
            }

            // Theme selector
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Appearance", style = MaterialTheme.typography.titleLarge)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }
            }

            // Floating Status Overlay toggle
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Floating Status Pill",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Live pill showing Reading / Drafting / Waiting states above WhatsApp.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isOverlayActive,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    if (!Settings.canDrawOverlays(context)) {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                        )
                                        Toast.makeText(
                                            context,
                                            "Grant overlay permission, then toggle again",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        MayaOverlayService.startOverlay(context)
                                        viewModel.updateConfig(mapOf("overlayEnabled" to true))
                                    }
                                } else {
                                    MayaOverlayService.stop(context)
                                    viewModel.updateConfig(mapOf("overlayEnabled" to false))
                                }
                            },
                            modifier = Modifier.testTag("floating_overlay_switch"),
                        )
                    }
                }
            }

            // AI Engine Status (keyless Firebase AI Logic)
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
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
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Gemini Backend", style = MaterialTheme.typography.titleLarge)
                            }
                            StatusBadge(text = "App Check Active", color = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            text = "Maya routes all multimodal reply generation through Firebase AI Logic " +
                                "(gemini-4-hydrogen with gemini-3.5-flash-lite failover). No client-side Gemini API key is required.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Android Keystore Encrypted Vault for optional user keys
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("Encrypted Keystore Vault", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            text = "Optional user-supplied tokens stored locally with Android Keystore AES-256-GCM " +
                                "encryption and excluded from cloud backups.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        // Optional Backup Key
                        OutlinedTextField(
                            value = backupKeyInput,
                            onValueChange = { backupKeyInput = it },
                            label = { Text("Optional Backup Provider Key") },
                            placeholder = {
                                Text(backupKeyMasked.ifBlank { "Not set (using Firebase AI Logic)" })
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            trailingIcon = {
                                if (backupKeyMasked.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            secureStore.removeSecret(SecureKeyStore.KEY_OPTIONAL_BACKUP_KEY)
                                            backupKeyMasked = ""
                                            Toast.makeText(context, "Key wiped from Keystore", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("wipe_backup_key_button"),
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove saved key")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_api_key_input"),
                        )

                        // Optional Webhook Token
                        OutlinedTextField(
                            value = webhookInput,
                            onValueChange = { webhookInput = it },
                            label = { Text("Optional Webhook Secret") },
                            placeholder = {
                                Text(webhookMasked.ifBlank { "Optional automation callback token" })
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            trailingIcon = {
                                if (webhookMasked.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            secureStore.removeSecret(SecureKeyStore.KEY_OPTIONAL_WEBHOOK_TOKEN)
                                            webhookMasked = ""
                                            Toast.makeText(context, "Webhook token wiped", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("wipe_webhook_token_button"),
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove webhook token")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("webhook_secret_input"),
                        )

                        Button(
                            onClick = {
                                var savedAny = false
                                if (backupKeyInput.isNotBlank()) {
                                    secureStore.putSecret(SecureKeyStore.KEY_OPTIONAL_BACKUP_KEY, backupKeyInput.trim())
                                    backupKeyMasked = secureStore.maskedPreview(SecureKeyStore.KEY_OPTIONAL_BACKUP_KEY)
                                    backupKeyInput = ""
                                    savedAny = true
                                }
                                if (webhookInput.isNotBlank()) {
                                    secureStore.putSecret(SecureKeyStore.KEY_OPTIONAL_WEBHOOK_TOKEN, webhookInput.trim())
                                    webhookMasked = secureStore.maskedPreview(SecureKeyStore.KEY_OPTIONAL_WEBHOOK_TOKEN)
                                    webhookInput = ""
                                    savedAny = true
                                }
                                Toast.makeText(
                                    context,
                                    if (savedAny) "Encrypted & stored in Android Keystore" else "Enter a value to save",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_keystore_secrets_button"),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Encrypt & Save Locally")
                        }
                    }
                }
            }

            // Explicit Privacy Consents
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Privacy Consents", style = MaterialTheme.typography.titleLarge)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Accessibility Context Reading", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Allow Maya to read visible WhatsApp text when armed.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = config.accessibilityConsentGranted,
                                onCheckedChange = { viewModel.setConsents(accessibility = it) },
                                modifier = Modifier.testTag("consent_accessibility_switch"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("One-Shot Screen Capture", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Allow in-memory MediaProjection capture when triggered manually.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = config.screenshotConsentGranted,
                                onCheckedChange = { viewModel.setConsents(screenshot = it) },
                                modifier = Modifier.testTag("consent_screenshot_switch"),
                            )
                        }
                    }
                }
            }

            // GitHub Actions Safe Build summary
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.BuildCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Text("GitHub Actions APK CI", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            text = "Configured in .github/workflows/build-apk.yml. Add base64-encoded GOOGLE_SERVICES_JSON " +
                                "(and optional RELEASE_KEYSTORE_BASE64, STORE_PASSWORD, KEY_PASSWORD) to repository secrets.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusBadge(
                            text = "Secrets kept out of git",
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
