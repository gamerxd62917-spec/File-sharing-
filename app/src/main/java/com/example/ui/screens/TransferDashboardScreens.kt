package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppStrings
import com.example.p2p.ActiveTransferState
import com.example.p2p.ConnectionType
import com.example.p2p.FileMetadataHelper
import com.example.p2p.TransferDirection
import com.example.p2p.TransferStatus
import com.example.ui.components.FileCategoryBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientActionButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSharePizzaColors

@Composable
fun ActiveTransferScreen(
    transferState: ActiveTransferState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpenCompleted: () -> Unit,
    onBackHome: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current

    LaunchedEffect(transferState.status) {
        if (transferState.status == TransferStatus.COMPLETED) {
            onOpenCompleted()
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = transferState.overallProgress,
        label = "overall_transfer_progress"
    )
    val percent = (animatedProgress * 100f).toInt()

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
            if (transferState.status == TransferStatus.IDLE) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = ext.accentPurple,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "No Active File Transfer",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Start sharing files or connect to a peer's SharePizza link to view real-time encrypted transfer speed, progress, and integrity telemetry.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GradientActionButton(
                                text = strings.backHome,
                                icon = Icons.Default.Home,
                                onClick = onBackHome,
                                testTagName = "transfer_idle_home_btn"
                            )
                        }
                    }
                }
                return@LazyColumn
            }

            // Peer Devices & Connection Status Card
            item {
                GlassCard(
                    accentBorder = when (transferState.status) {
                        TransferStatus.FAILED, TransferStatus.DECLINED, TransferStatus.CANCELLED -> ext.dangerRose
                        TransferStatus.COMPLETED -> ext.verifiedGreen
                        TransferStatus.PAUSED -> ext.warningAmber
                        else -> ext.accentBlue
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPillBadge(
                            text = transferState.status.name.replace("_", " "),
                            color = when (transferState.status) {
                                TransferStatus.TRANSFERRING, TransferStatus.VERIFYING -> ext.accentBlue
                                TransferStatus.PAUSED -> ext.warningAmber
                                TransferStatus.COMPLETED -> ext.verifiedGreen
                                TransferStatus.FAILED, TransferStatus.CANCELLED, TransferStatus.DECLINED -> ext.dangerRose
                                else -> ext.accentPurple
                            }
                        )
                        StatusPillBadge(
                            text = when (transferState.connectionType) {
                                ConnectionType.DIRECT_P2P -> "Direct P2P"
                                ConnectionType.RELAYED_WSS_TURN -> "Relayed (TURN/WSS)"
                                ConnectionType.LOOPBACK_LOCAL -> "Local P2P"
                            },
                            color = ext.verifiedGreen
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DevicePillBox(
                            label = strings.senderLabel,
                            deviceName = transferState.senderDevice.ifBlank { "Sender" },
                            accent = ext.accentPurple,
                            modifier = Modifier.weight(1f)
                        )
                        DevicePillBox(
                            label = strings.receiverLabel,
                            deviceName = transferState.receiverDevice.ifBlank { "Receiver" },
                            accent = ext.accentBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Progress & Live Telemetry Card
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = transferState.currentFileName.ifBlank {
                                    if (transferState.status == TransferStatus.AWAITING_APPROVAL) "Waiting for sender approval..."
                                    else "Preparing encrypted stream..."
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "File ${(transferState.currentFileIndex + 1).coerceAtMost(transferState.totalFiles.coerceAtLeast(1))} of ${transferState.totalFiles} • ${FileMetadataHelper.formatBytes(transferState.totalBytesTransferred)} / ${FileMetadataHelper.formatBytes(transferState.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ext.accentBlue
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Gradient Progress Track
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress.coerceIn(0.02f, 1f))
                                .height(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(ext.accentPurple, ext.accentBlue, ext.accentOrange)
                                    )
                                )
                        )
                    }

                    if (transferState.totalFiles > 1 && transferState.currentFileTotalBytes > 0L) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { transferState.currentFileProgress },
                            color = ext.accentOrange,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Speed, ETA, Chunks Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricTile(
                            label = strings.speedLabel,
                            value = FileMetadataHelper.formatSpeed(transferState.speedBytesPerSec),
                            color = ext.accentBlue,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = strings.etaLabel,
                            value = FileMetadataHelper.formatEta(transferState.etaSeconds),
                            color = ext.accentOrange,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = strings.chunksLabel,
                            value = "${transferState.chunksProcessed}",
                            color = ext.accentPurple,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (!transferState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.dangerRose.copy(alpha = 0.14f))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Error, contentDescription = null, tint = ext.dangerRose)
                            Text(
                                text = transferState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.dangerRose
                            )
                        }
                    }
                }
            }

            // Pause / Resume / Cancel / Retry Controls
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    when (transferState.status) {
                        TransferStatus.TRANSFERRING, TransferStatus.PAUSED, TransferStatus.AWAITING_APPROVAL -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (transferState.status == TransferStatus.PAUSED) {
                                    Button(
                                        onClick = onResume,
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.verifiedGreen),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("resume_transfer_btn")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.resume, color = Color.White)
                                    }
                                } else {
                                    Button(
                                        onClick = onPause,
                                        colors = ButtonDefaults.buttonColors(containerColor = ext.warningAmber),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("pause_transfer_btn")
                                    ) {
                                        Icon(Icons.Default.Pause, contentDescription = null, tint = Color.Black)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.pause, color = Color.Black)
                                    }
                                }

                                OutlinedButton(
                                    onClick = onCancel,
                                    border = BorderStroke(1.dp, ext.dangerRose),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("cancel_transfer_btn")
                                ) {
                                    Icon(Icons.Default.Cancel, contentDescription = null, tint = ext.dangerRose)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.cancel, color = ext.dangerRose)
                                }
                            }
                        }

                        TransferStatus.FAILED, TransferStatus.CANCELLED, TransferStatus.DECLINED -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (transferState.direction == TransferDirection.RECEIVE && !transferState.lastShareLink.isNullOrBlank()) {
                                    GradientActionButton(
                                        text = strings.retry,
                                        icon = Icons.Default.Refresh,
                                        onClick = onRetry,
                                        testTagName = "retry_transfer_btn"
                                    )
                                }
                                OutlinedButton(
                                    onClick = onBackHome,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Text(strings.backHome)
                                }
                            }
                        }

                        TransferStatus.COMPLETED -> {
                            GradientActionButton(
                                text = "View Verified Summary",
                                icon = Icons.Default.Verified,
                                onClick = onOpenCompleted,
                                testTagName = "open_completed_summary_btn"
                            )
                        }

                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
fun TransferCompletedScreen(
    transferState: ActiveTransferState,
    onDoneHome: () -> Unit,
    onSendMore: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current
    val context = LocalContext.current

    val durationMs = (transferState.finishedAtMs - transferState.startedAtMs).coerceAtLeast(100L)
    val avgSpeed = (transferState.totalBytesTransferred * 1000L) / durationMs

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
            item {
                GlassCard(
                    accentBorder = ext.verifiedGreen,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(ext.verifiedGreen.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Transfer complete",
                                tint = ext.verifiedGreen,
                                modifier = Modifier.size(42.dp)
                            )
                        }

                        Text(
                            text = strings.transferCompletedTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        StatusPillBadge(
                            text = strings.sha256Verified,
                            color = ext.verifiedGreen,
                            icon = Icons.Default.Verified
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricTile(
                                label = "Transferred",
                                value = FileMetadataHelper.formatBytes(transferState.totalBytesTransferred),
                                color = ext.accentBlue,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Avg Speed",
                                value = FileMetadataHelper.formatSpeed(avgSpeed),
                                color = ext.accentPurple,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "Duration",
                                value = FileMetadataHelper.formatEta(durationMs / 1000L),
                                color = ext.accentOrange,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Saved Files with Open / Share actions (Receiver)
            if (transferState.savedFiles.isNotEmpty()) {
                item {
                    Text(
                        text = "Saved & Verified Files",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(transferState.savedFiles) { saved ->
                    GlassCard(
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FileCategoryBadge(
                                category = FileMetadataHelper.categorize(saved.name, saved.mimeType)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = saved.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${FileMetadataHelper.formatBytes(saved.sizeBytes)} • ${saved.displayLocation}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "SHA-256: ${saved.sha256Hex.take(24)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.verifiedGreen,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = {
                                    try {
                                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(saved.savedUri, saved.mimeType)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(openIntent, strings.openFile))
                                    } catch (_: Exception) {
                                    }
                                },
                                modifier = Modifier.testTag("open_saved_file_${saved.name}")
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = "Open ${saved.name}", tint = ext.accentBlue)
                            }
                            IconButton(
                                onClick = {
                                    try {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = saved.mimeType
                                            putExtra(Intent.EXTRA_STREAM, saved.savedUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share ${saved.name}"))
                                    } catch (_: Exception) {
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share ${saved.name}", tint = ext.accentPurple)
                            }
                        }
                    }
                }
            } else if (transferState.verifiedHashes.isNotEmpty()) {
                item {
                    Text(
                        text = "Cryptographic SHA-256 Receipts",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(transferState.verifiedHashes.entries.toList()) { (name, hash) ->
                    GlassCard(contentPadding = PaddingValues(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = "SHA-256: $hash",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.verifiedGreen
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientActionButton(
                        text = strings.shareFilesCta,
                        icon = Icons.Default.Share,
                        onClick = onSendMore,
                        testTagName = "completed_send_more_btn"
                    )
                    OutlinedButton(
                        onClick = onDoneHome,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("completed_back_home_btn")
                    ) {
                        Text(strings.backHome)
                    }
                }
            }
        }
    }
}

@Composable
private fun DevicePillBox(
    label: String,
    deviceName: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.12f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Smartphone, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent)
        }
        Text(
            text = deviceName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
