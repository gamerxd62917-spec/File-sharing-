package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.i18n.LocalAppStrings
import com.example.p2p.FileCategory
import com.example.p2p.FileMetadataHelper
import com.example.p2p.SelectedFileItem
import com.example.p2p.ShareSessionConfig
import com.example.ui.components.FileCategoryBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientActionButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSharePizzaColors

@Composable
fun SendFilesScreen(
    selectedFiles: List<SelectedFileItem>,
    config: ShareSessionConfig,
    isStartingSession: Boolean,
    onAddFiles: (List<Uri>) -> Unit,
    onAddFolder: (Uri) -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearFiles: () -> Unit,
    onUpdateConfig: ((ShareSessionConfig) -> ShareSessionConfig) -> Unit,
    onStartSharing: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current
    var showPassword by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> onAddFiles(uris) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri -> if (treeUri != null) onAddFolder(treeUri) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris -> onAddFiles(uris) }

    val totalBytes = remember(selectedFiles) { selectedFiles.sumOf { it.sizeBytes } }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // File & Folder Picker Controls
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.selectedFilesTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (selectedFiles.isNotEmpty()) {
                            TextButton(
                                onClick = onClearFiles,
                                modifier = Modifier.testTag("send_clear_files_btn")
                            ) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.clearAll)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ext.accentPurple.copy(alpha = 0.16f),
                                contentColor = ext.accentPurple
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("send_pick_files_btn")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.selectFiles, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalButton(
                            onClick = { folderPicker.launch(null) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ext.accentBlue.copy(alpha = 0.16f),
                                contentColor = ext.accentBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("send_pick_folder_btn")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.selectFolder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("send_pick_media_btn")
                    ) {
                        Icon(
                            Icons.Default.PermMedia,
                            contentDescription = null,
                            tint = ext.accentOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.selectMedia)
                    }

                    if (selectedFiles.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${selectedFiles.size} file(s)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${strings.totalSize}: ${FileMetadataHelper.formatBytes(totalBytes)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ext.accentBlue
                            )
                        }
                    }
                }
            }

            // Empty Queue Notice
            if (selectedFiles.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No files selected yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.dropZoneSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Selected File List with Previews
            items(selectedFiles, key = { it.id }) { file ->
                GlassCard(
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (file.category == FileCategory.IMAGE) {
                            AsyncImage(
                                model = file.uri,
                                contentDescription = file.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, ext.glassBorder, RoundedCornerShape(12.dp))
                            )
                        } else {
                            FileCategoryBadge(category = file.category)
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${FileMetadataHelper.formatBytes(file.sizeBytes)} • ${file.relativePath}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { onRemoveFile(file.id) },
                            modifier = Modifier.testTag("remove_file_${file.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove ${file.name}",
                                tint = ext.dangerRose
                            )
                        }
                    }
                }
            }

            // Session Security & Controls Card
            item {
                GlassCard(
                    accentBorder = ext.accentBlue,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = ext.accentBlue)
                        Text(
                            text = strings.securityOptions,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    StatusPillBadge(
                        text = "AES-256-GCM • ECDH P-256 • Key in #fragment only",
                        color = ext.verifiedGreen,
                        icon = Icons.Default.Key
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Password Protection Toggle
                    ToggleOptionRow(
                        title = strings.passwordProtection,
                        subtitle = "PBKDF2-HMAC-SHA256 verified passphrase",
                        checked = config.passwordEnabled,
                        testTag = "toggle_password_protection",
                        onCheckedChange = { enabled ->
                            onUpdateConfig { it.copy(passwordEnabled = enabled) }
                        }
                    )

                    if (config.passwordEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = config.password,
                            onValueChange = { pw -> onUpdateConfig { it.copy(password = pw) } },
                            label = { Text(strings.passwordPlaceholder) },
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle password visibility"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("session_password_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Require Sender Approval
                    ToggleOptionRow(
                        title = strings.senderApproval,
                        subtitle = "Approve each receiver device before streaming starts",
                        checked = config.requireSenderApproval,
                        testTag = "toggle_sender_approval",
                        onCheckedChange = { checked ->
                            onUpdateConfig { it.copy(requireSenderApproval = checked) }
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // One-Time Download
                    ToggleOptionRow(
                        title = strings.oneTimeDownload,
                        subtitle = "Auto-close room after first verified download",
                        checked = config.oneTimeDownload,
                        testTag = "toggle_one_time_download",
                        onCheckedChange = { checked ->
                            onUpdateConfig { it.copy(oneTimeDownload = checked) }
                        }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Session Expiration Chips
                    Text(
                        text = strings.sessionExpiry,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15 to "15m", 60 to "1h", 360 to "6h", 1440 to "24h").forEach { (mins, label) ->
                            FilterChip(
                                selected = config.expiryMinutes == mins,
                                onClick = { onUpdateConfig { it.copy(expiryMinutes = mins) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Chunk Size Selector
                    Text(
                        text = strings.chunkSizeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(64, 256, 512).forEach { kb ->
                            FilterChip(
                                selected = config.chunkSizeKb == kb,
                                onClick = { onUpdateConfig { it.copy(chunkSizeKb = kb) } },
                                label = { Text("$kb KB") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Max Receivers Stepper
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.maxReceivers,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    onUpdateConfig { it.copy(maxReceivers = (it.maxReceivers - 1).coerceAtLeast(1)) }
                                },
                                enabled = !config.oneTimeDownload && config.maxReceivers > 1
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease max receivers")
                            }
                            Text(
                                text = if (config.oneTimeDownload) "1" else "${config.maxReceivers}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ext.accentPurple,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            IconButton(
                                onClick = {
                                    onUpdateConfig { it.copy(maxReceivers = (it.maxReceivers + 1).coerceAtMost(10)) }
                                },
                                enabled = !config.oneTimeDownload && config.maxReceivers < 10
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase max receivers")
                            }
                        }
                    }
                }
            }

            // Primary Start Sharing Button
            item {
                if (isStartingSession) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ext.accentPurple)
                    }
                } else {
                    GradientActionButton(
                        text = strings.startEncryptedShare,
                        icon = Icons.Default.RocketLaunch,
                        enabled = selectedFiles.isNotEmpty(),
                        onClick = onStartSharing,
                        testTagName = "start_encrypted_share_btn"
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
