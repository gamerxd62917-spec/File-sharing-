package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppStrings
import com.example.p2p.ActiveShareSession
import com.example.p2p.FileMetadataHelper
import com.example.p2p.QrCodeUtils
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientActionButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSharePizzaColors
import kotlinx.coroutines.delay

@Composable
fun QrSharingScreen(
    session: ActiveShareSession?,
    onApprovePeer: (String) -> Unit,
    onDeclinePeer: (String) -> Unit,
    onStopSession: () -> Unit,
    onOpenReceiveWithLink: (String) -> Unit,
    onOpenTransferDashboard: () -> Unit,
    onShowToast: (String) -> Unit,
    onNavigateSend: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    if (session == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(modifier = Modifier.widthIn(max = 460.dp)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = null,
                        tint = ext.accentPurple,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "No Active Share Session",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Select files or a folder to start an encrypted P2P room with a scannable QR code.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GradientActionButton(
                        text = strings.shareFilesCta,
                        icon = Icons.Default.QrCode2,
                        onClick = onNavigateSend,
                        testTagName = "qr_empty_go_send_btn"
                    )
                }
            }
        }
        return
    }

    val qrBitmap = remember(session.shareUrl) {
        QrCodeUtils.generateQrBitmap(session.shareUrl, sizePx = 680)
    }

    var remainingSec by remember(session.expiresAtMs) {
        mutableLongStateOf(((session.expiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L))
    }
    LaunchedEffect(session.expiresAtMs) {
        while (remainingSec > 0L) {
            delay(1000L)
            remainingSec = ((session.expiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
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
            // Incoming Receiver Approval Requests (High Priority at Top!)
            if (session.pendingApprovals.isNotEmpty()) {
                item {
                    Text(
                        text = strings.incomingRequests,
                        style = MaterialTheme.typography.titleMedium,
                        color = ext.accentOrange
                    )
                }
                items(session.pendingApprovals, key = { it.peerId }) { req ->
                    GlassCard(
                        accentBorder = ext.accentOrange,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, tint = ext.accentOrange)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = req.deviceName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Peer ${req.remoteAddress} requests encrypted transfer",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onApprovePeer(req.peerId) },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.verifiedGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("approve_peer_${req.peerId}")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.approve, color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { onDeclinePeer(req.peerId) },
                                border = BorderStroke(1.dp, ext.dangerRose),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("decline_peer_${req.peerId}")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = ext.dangerRose, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.decline, color = ext.dangerRose)
                            }
                        }
                    }
                }
            }

            // Main QR Code & Share Link Card
            item {
                GlassCard(
                    accentBorder = ext.accentPurple,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = session.roomId,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = ext.accentPurple
                            )
                            Text(
                                text = "${session.files.size} file(s) • ${FileMetadataHelper.formatBytes(session.totalSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPillBadge(
                            text = "Expires ${FileMetadataHelper.formatEta(remainingSec)}",
                            color = if (remainingSec > 300) ext.verifiedGreen else ext.warningAmber
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Crisp ZXing QR Bitmap
                    if (qrBitmap != null) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "SharePizza QR Code for room ${session.roomId}",
                                modifier = Modifier
                                    .size(240.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .border(2.dp, ext.accentPurple.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                    .testTag("session_qr_image")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Share URL preview box (highlights fragment secret stays client-side)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = session.shareUrl,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Copy & Native Share Link
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(session.shareUrl))
                                onShowToast(strings.linkCopied)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ext.accentPurple.copy(alpha = 0.16f),
                                contentColor = ext.accentPurple
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("copy_share_link_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.copyLink)
                        }

                        FilledTonalButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "SharePizza Encrypted Transfer (${session.roomId})")
                                    putExtra(Intent.EXTRA_TEXT, session.shareUrl)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, strings.shareLink))
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ext.accentBlue.copy(alpha = 0.16f),
                                contentColor = ext.accentBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("native_share_link_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.shareLink)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Save QR PNG & Share QR PNG
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (qrBitmap != null && QrCodeUtils.saveQrToDownloads(context, qrBitmap, session.roomId)) {
                                    onShowToast(strings.qrSaved)
                                } else {
                                    onShowToast("Unable to save QR image.")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ext.glassBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("download_qr_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = ext.accentOrange, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.downloadQr)
                        }

                        OutlinedButton(
                            onClick = {
                                val uri = qrBitmap?.let { QrCodeUtils.exportQrToShareableUri(context, it, session.roomId) }
                                if (uri != null) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_TEXT, session.shareUrl)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, strings.shareQr))
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ext.glassBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_qr_btn")
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = ext.accentPurple, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.shareQr)
                        }
                    }
                }
            }

            // Network & Security Telemetry Card
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Peer-to-Peer Endpoint & Security",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    EndpointInfoRow(
                        icon = Icons.Default.Router,
                        label = "Direct LAN Endpoint",
                        value = "${session.localIp}:${session.localPort}",
                        tint = ext.accentBlue
                    )
                    EndpointInfoRow(
                        icon = Icons.Default.Public,
                        label = "STUN Reflexive IP",
                        value = session.publicEndpoint ?: "LAN / NAT restricted",
                        tint = if (session.stunReachable) ext.verifiedGreen else ext.warningAmber
                    )
                    EndpointInfoRow(
                        icon = Icons.Default.Lock,
                        label = "Security Guards",
                        value = buildString {
                            append("AES-256-GCM")
                            if (session.config.passwordEnabled) append(" • Password")
                            if (session.config.oneTimeDownload) append(" • 1-Time")
                            if (session.config.requireSenderApproval) append(" • Approval")
                        },
                        tint = ext.accentPurple
                    )
                    EndpointInfoRow(
                        icon = Icons.Default.Speed,
                        label = "Peers & Downloads",
                        value = "${session.activeReceiversCount} active / ${session.completedDownloadsCount} completed (max ${session.config.maxReceivers})",
                        tint = ext.accentOrange
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Open Receiver Page (also lets user run a real loopback encrypted transfer test!)
                    OutlinedButton(
                        onClick = { onOpenReceiveWithLink(session.shareUrl) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_receiver_page_btn")
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Receiver View (Verify / Self-Test)")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onOpenTransferDashboard,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_transfer_dashboard_btn")
                    ) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = ext.accentPurple, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.activeTransferTitle)
                    }
                }
            }

            // End Session Button
            item {
                OutlinedButton(
                    onClick = onStopSession,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ext.dangerRose.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("stop_session_btn")
                ) {
                    Icon(Icons.Default.StopCircle, contentDescription = null, tint = ext.dangerRose)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.stopSession, color = ext.dangerRose, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun EndpointInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    tint: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
