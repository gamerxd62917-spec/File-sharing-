package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TransferHistoryEntity
import com.example.i18n.LocalAppStrings
import com.example.p2p.ActiveShareSession
import com.example.p2p.FileMetadataHelper
import com.example.p2p.SelectedFileItem
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientActionButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSharePizzaColors

@Composable
fun HomeScreen(
    selectedFiles: List<SelectedFileItem>,
    activeSession: ActiveShareSession?,
    history: List<TransferHistoryEntity>,
    onFilesPicked: (List<Uri>) -> Unit,
    onFolderPicked: (Uri) -> Unit,
    onNavigateSend: () -> Unit,
    onNavigateQrSession: () -> Unit,
    onNavigateReceive: () -> Unit,
    onNavigateQrScanner: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigatePrivacy: () -> Unit,
    onNavigateFaq: () -> Unit,
    onNavigateAbout: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onFilesPicked(uris)
            onNavigateSend()
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onFolderPicked(treeUri)
            onNavigateSend()
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onFilesPicked(uris)
            onNavigateSend()
        }
    }

    val totalVolumeBytes = history.sumOf { it.totalBytes } + (activeSession?.totalSizeBytes ?: 0L)
    val verifiedCount = history.count { it.status == "COMPLETED" }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Hero Banner Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .border(1.dp, ext.glassBorder, RoundedCornerShape(26.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_p2p_1797172062614),
                        contentDescription = "SharePizza Encrypted Peer-to-Peer Network",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xF0101014),
                                        Color(0xD8101014),
                                        Color(0x66101014)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPillBadge(
                                text = strings.encryptionBadge,
                                color = ext.accentBlue,
                                icon = Icons.Default.Lock
                            )
                            StatusPillBadge(
                                text = strings.zeroAccountBadge,
                                color = ext.accentOrange
                            )
                        }

                        Text(
                            text = strings.heroTitle,
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )

                        Text(
                            text = strings.heroSubtitle,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFFD4D8E8)
                        )
                    }
                }
            }

            // Active Hosting Banner (if live session exists)
            if (activeSession != null) {
                item {
                    GlassCard(
                        accentBorder = ext.verifiedGreen,
                        onClick = onNavigateQrSession,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("active_session_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(ext.verifiedGreen.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WifiTethering,
                                    contentDescription = "Active live share session",
                                    tint = ext.verifiedGreen
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Live Room • ${activeSession.roomId}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = ext.verifiedGreen
                                )
                                Text(
                                    text = "${activeSession.files.size} file(s) • ${FileMetadataHelper.formatBytes(activeSession.totalSizeBytes)} • Tap to view QR",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Open QR Session",
                                tint = ext.verifiedGreen
                            )
                        }
                    }
                }
            }

            // 2. Main Interactive Upload Drop Zone Card
            item {
                GlassCard(
                    accentBorder = ext.accentPurple,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        ext.accentPurple.copy(alpha = 0.12f),
                                        ext.accentBlue.copy(alpha = 0.10f),
                                        ext.accentOrange.copy(alpha = 0.08f)
                                    )
                                )
                            )
                            .border(
                                width = 1.5.dp,
                                color = ext.accentPurple.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable { filePicker.launch(arrayOf("*/*")) }
                            .testTag("home_drop_zone")
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(ext.accentPurple.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudUpload,
                                    contentDescription = "Upload files",
                                    tint = ext.accentPurple,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = strings.dropZoneTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = strings.dropZoneSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Select Files & Select Folder buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                .testTag("home_select_files_btn")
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
                                .testTag("home_select_folder_btn")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.selectFolder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ext.glassBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_select_media_btn")
                        ) {
                            Icon(
                                Icons.Default.PermMedia,
                                contentDescription = null,
                                tint = ext.accentOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.selectMedia, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        OutlinedButton(
                            onClick = onNavigateQrScanner,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ext.glassBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("home_scan_qr_btn")
                        ) {
                            Icon(
                                Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.scanQrCta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    GradientActionButton(
                        text = if (selectedFiles.isEmpty()) strings.shareFilesCta else "${strings.shareFilesCta} (${selectedFiles.size})",
                        icon = Icons.Default.QrCode2,
                        onClick = onNavigateSend,
                        testTagName = "home_share_files_cta"
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onNavigateReceive,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("home_receive_link_btn")
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = null,
                            tint = ext.accentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.receiveFilesCta, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            // 3. Active Transfer Statistics Row
            item {
                Text(
                    text = strings.activeStatsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMiniCard(
                        label = strings.statActiveRooms,
                        value = if (activeSession != null) "1" else "0",
                        accent = ext.accentPurple,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniCard(
                        label = strings.statTotalShared,
                        value = FileMetadataHelper.formatBytes(totalVolumeBytes),
                        accent = ext.accentBlue,
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniCard(
                        label = strings.statVerifiedTransfers,
                        value = "$verifiedCount",
                        accent = ext.verifiedGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 4. Privacy & Encryption Highlights Card
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = "End-to-end encryption verified",
                            tint = ext.verifiedGreen,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = strings.quickLinksTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.turnDisclosure,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    QuickLinkRow(
                        icon = Icons.Default.History,
                        title = strings.transferHistoryTitle,
                        subtitle = "${history.size} recorded",
                        tint = ext.accentBlue,
                        testTag = "home_shortcut_history",
                        onClick = onNavigateHistory
                    )
                    QuickLinkRow(
                        icon = Icons.Default.Security,
                        title = strings.privacySecurityTitle,
                        subtitle = "AES-256-GCM • ECDH • STUN/WSS",
                        tint = ext.accentPurple,
                        testTag = "home_shortcut_privacy",
                        onClick = onNavigatePrivacy
                    )
                    QuickLinkRow(
                        icon = Icons.Default.HelpOutline,
                        title = strings.faqTitle,
                        subtitle = "P2P, large files, folders & NAT",
                        tint = ext.accentOrange,
                        testTag = "home_shortcut_faq",
                        onClick = onNavigateFaq
                    )
                    QuickLinkRow(
                        icon = Icons.Default.Info,
                        title = strings.aboutUsTitle,
                        subtitle = "Architecture & compatibility",
                        tint = ext.verifiedGreen,
                        testTag = "home_shortcut_about",
                        onClick = onNavigateAbout
                    )
                }
            }

            // 5. Footer
            item {
                Text(
                    text = strings.footerTagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun StatMiniCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tint.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = "Open $title",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
