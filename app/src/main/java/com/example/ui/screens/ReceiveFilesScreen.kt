package com.example.ui.screens

import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppStrings
import com.example.p2p.ActiveShareSession
import com.example.p2p.ConnectionType
import com.example.p2p.FileMetadataHelper
import com.example.p2p.InspectedRemoteSession
import com.example.p2p.QrCodeUtils
import com.example.ui.components.FileCategoryBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientActionButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSharePizzaColors
import com.example.viewmodel.ReceiveUiState

@Composable
fun ReceiveFilesScreen(
    uiState: ReceiveUiState,
    inspectedSession: InspectedRemoteSession?,
    localHostedSession: ActiveShareSession?,
    onLinkChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onInspectLink: (String) -> Unit,
    onOpenCameraScanner: () -> Unit,
    onAcceptTransfer: () -> Unit,
    onDeclineTransfer: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // Zero-permission Photo Picker for decoding QR codes from saved screenshots/photos
    val qrGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                @Suppress("DEPRECATION")
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } else {
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                val decoded = QrCodeUtils.decodeFromBitmap(bitmap)
                if (!decoded.isNullOrBlank()) {
                    onLinkChange(decoded)
                    onInspectLink(decoded)
                } else {
                    onShowMessage("No SharePizza QR code found in the selected image.")
                }
            } catch (_: Exception) {
                onShowMessage("Unable to decode QR from image.")
            }
        }
    }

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
            // Link & QR Input Card
            item {
                GlassCard(
                    accentBorder = ext.accentBlue,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.receiveTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Paste an encrypted SharePizza link or scan a sender's QR code to inspect files before downloading.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = uiState.linkInput,
                        onValueChange = onLinkChange,
                        label = { Text(strings.pasteLinkPlaceholder) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = ext.accentBlue) },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    clipboard.getText()?.text?.let { pasted ->
                                        onLinkChange(pasted)
                                    }
                                },
                                modifier = Modifier.testTag("paste_link_btn")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste link from clipboard")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("receive_link_input")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenCameraScanner,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ext.accentPurple.copy(alpha = 0.16f),
                                contentColor = ext.accentPurple
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("receive_camera_scan_btn")
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.scanWithCamera, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalButton(
                            onClick = {
                                qrGalleryPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ext.accentBlue.copy(alpha = 0.16f),
                                contentColor = ext.accentBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("receive_gallery_qr_btn")
                        ) {
                            Icon(Icons.Default.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.scanFromGallery, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (localHostedSession != null && inspectedSession == null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                onLinkChange(localHostedSession.shareUrl)
                                onInspectLink(localHostedSession.shareUrl)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ext.verifiedGreen.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("connect_active_local_session_btn")
                        ) {
                            Text(
                                text = "Use Active Local Room (${localHostedSession.roomId})",
                                color = ext.verifiedGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (uiState.isConnecting) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = ext.accentBlue,
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    text = "Performing ECDH P-256 handshake & decrypting manifest...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.accentBlue
                                )
                            }
                        }
                    } else {
                        GradientActionButton(
                            text = strings.connectPeer,
                            icon = Icons.Default.Lock,
                            enabled = uiState.linkInput.isNotBlank(),
                            onClick = { onInspectLink(uiState.linkInput) },
                            testTagName = "receive_inspect_btn"
                        )
                    }

                    if (!uiState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.dangerRose.copy(alpha = 0.14f))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ext.dangerRose)
                            Text(
                                text = uiState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.dangerRose
                            )
                        }
                    }
                }
            }

            // Inspected Remote Session Preview (Explicit Consent Gate!)
            if (inspectedSession != null) {
                item {
                    GlassCard(
                        accentBorder = ext.verifiedGreen,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Smartphone, contentDescription = null, tint = ext.accentBlue)
                                Column {
                                    Text(
                                        text = strings.senderLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = inspectedSession.senderDeviceName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            StatusPillBadge(
                                text = when (inspectedSession.connectionType) {
                                    ConnectionType.DIRECT_P2P -> "Direct P2P"
                                    ConnectionType.RELAYED_WSS_TURN -> "Relayed"
                                    ConnectionType.LOOPBACK_LOCAL -> "Local P2P"
                                },
                                color = ext.verifiedGreen,
                                icon = Icons.Default.VerifiedUser
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        StatusPillBadge(
                            text = inspectedSession.cipherSuite,
                            color = ext.accentPurple,
                            icon = Icons.Default.Key
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = strings.consentNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.accentOrange
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${inspectedSession.files.size} file(s) • Room ${inspectedSession.roomId}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = FileMetadataHelper.formatBytes(inspectedSession.totalSizeBytes),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ext.accentBlue
                            )
                        }
                    }
                }

                // Shared Files List
                items(inspectedSession.files) { remoteFile ->
                    GlassCard(
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FileCategoryBadge(
                                category = FileMetadataHelper.categorize(remoteFile.name, remoteFile.mimeType)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = remoteFile.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${FileMetadataHelper.formatBytes(remoteFile.sizeBytes)} • ${remoteFile.relativePath}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Password Prompt (if protected) + Accept / Decline Buttons
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        if (inspectedSession.passwordRequired) {
                            OutlinedTextField(
                                value = uiState.passwordInput,
                                onValueChange = onPasswordChange,
                                label = { Text(strings.passwordPlaceholder) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = ext.accentOrange) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("receive_password_input")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        GradientActionButton(
                            text = strings.acceptTransfer,
                            icon = Icons.Default.Download,
                            onClick = onAcceptTransfer,
                            testTagName = "accept_transfer_btn"
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = onDeclineTransfer,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ext.dangerRose.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("decline_transfer_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = ext.dangerRose, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.decline, color = ext.dangerRose, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
