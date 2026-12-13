package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TransferHistoryEntity
import com.example.data.UserPreferences
import com.example.i18n.LocalAppStrings
import com.example.p2p.FileMetadataHelper
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientActionButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSharePizzaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TransferHistoryScreen(
    history: List<TransferHistoryEntity>,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current
    var filter by remember { mutableStateOf("ALL") }

    val filtered = remember(history, filter) {
        when (filter) {
            "SEND" -> history.filter { it.direction == "SEND" }
            "RECEIVE" -> history.filter { it.direction == "RECEIVE" }
            else -> history
        }
    }
    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ALL" to "All", "SEND" to "Sent", "RECEIVE" to "Received").forEach { (key, label) ->
                            FilterChip(
                                selected = filter == key,
                                onClick = { filter = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (history.isNotEmpty()) {
                        TextButton(
                            onClick = onClearAll,
                            modifier = Modifier.testTag("clear_history_btn")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.clearAll)
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = strings.emptyHistoryTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.emptyHistorySubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    val isSend = item.direction == "SEND"
                    val tint = if (isSend) ext.accentPurple else ext.accentBlue
                    GlassCard(contentPadding = PaddingValues(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSend) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                    contentDescription = item.direction,
                                    tint = tint
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.fileSummary,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${FileMetadataHelper.formatBytes(item.totalBytes)} • ${item.peerDeviceName} • ${dateFmt.format(Date(item.timestampMs))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPillBadge(
                                        text = item.status,
                                        color = if (item.status == "COMPLETED") ext.verifiedGreen else ext.dangerRose
                                    )
                                    if (item.sha256Preview.isNotBlank()) {
                                        StatusPillBadge(
                                            text = "SHA ${item.sha256Preview.take(8)}",
                                            color = ext.accentBlue
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { onDeleteItem(item.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete history entry", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacySecurityScreen(
    preferences: UserPreferences,
    onUpdateDeviceName: (String) -> Unit,
    onUpdateSignalingUrl: (String) -> Unit,
    onUpdateChunkSize: (Int) -> Unit,
    onNavigateFaq: () -> Unit,
    onNavigateAbout: () -> Unit,
    onSavedFeedback: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current

    var deviceNameInput by remember(preferences.deviceName) { mutableStateOf(preferences.deviceName) }
    var signalingInput by remember(preferences.signalingServerUrl) { mutableStateOf(preferences.signalingServerUrl) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Security Vault Visual Card
            item {
                GlassCard(
                    accentBorder = ext.accentPurple,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_security_vault_1797172062804),
                        contentDescription = "SharePizza Cryptographic Security Shield",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(175.dp)
                    )
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPillBadge(
                            text = "Zero-Knowledge End-to-End Encryption",
                            color = ext.verifiedGreen,
                            icon = Icons.Default.VerifiedUser
                        )
                        Text(
                            text = "Cryptographic Guarantees",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SecuritySpecBullet("Cipher Suite", "AES-256-GCM authenticated encryption with unique 96-bit nonces and per-chunk AAD.")
                        SecuritySpecBullet("Key Exchange", "Ephemeral ECDH P-256 (secp256r1) combined with out-of-band 256-bit #fragment key via HKDF-SHA256.")
                        SecuritySpecBullet("Integrity Verification", "Streaming SHA-256 checksum computed on sender and verified byte-for-byte on receiver.")
                        SecuritySpecBullet("Password Protection", "Optional PBKDF2-HMAC-SHA256 (100,000 iterations) proof — plaintext passphrases never cross the network.")
                        SecuritySpecBullet("Zero Server Storage", "No accounts, no permanent cloud buckets, automatic session expiration, and instant memory key wipe.")
                    }
                }
            }

            // Honest Privacy & TURN Relay Disclosure
            item {
                GlassCard(accentBorder = ext.accentOrange, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = ext.accentOrange)
                        Text(
                            text = "Relay Disclosure & Practical Limitations",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.turnDisclosure,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.limitationsNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Device & Global Signaling Configuration
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = ext.accentBlue)
                        Text(
                            text = "Peer Identity & Signaling Settings",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = deviceNameInput,
                        onValueChange = { deviceNameInput = it },
                        label = { Text("Device Display Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_device_name_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = signalingInput,
                        onValueChange = { signalingInput = it },
                        label = { Text("Optional WSS Signaling Server (wss://...)") },
                        placeholder = { Text("wss://signal.yourdomain.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_signaling_url_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Default Chunk Size", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(64, 256, 512).forEach { kb ->
                            FilterChip(
                                selected = preferences.defaultChunkSizeKb == kb,
                                onClick = { onUpdateChunkSize(kb) },
                                label = { Text("$kb KB") }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    GradientActionButton(
                        text = "Save Settings",
                        icon = Icons.Default.Save,
                        onClick = {
                            onUpdateDeviceName(deviceNameInput)
                            onUpdateSignalingUrl(signalingInput)
                            onSavedFeedback()
                        },
                        testTagName = "save_settings_btn"
                    )
                }
            }

            // Links to FAQ & About
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onNavigateFaq,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("privacy_go_faq_btn")
                    ) {
                        Icon(Icons.Default.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.faqTitle)
                    }
                    OutlinedButton(
                        onClick = onNavigateAbout,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("privacy_go_about_btn")
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.aboutUsTitle)
                    }
                }
            }
        }
    }
}

@Composable
private fun SecuritySpecBullet(title: String, detail: String) {
    val ext = LocalSharePizzaColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = Icons.Default.Key,
            contentDescription = null,
            tint = ext.accentBlue,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(15.dp)
        )
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FaqScreen() {
    val ext = LocalSharePizzaColors.current
    val faqs = remember {
        listOf(
            "How does SharePizza encrypt my files?" to
                "Before a single byte leaves your device, SharePizza performs an ephemeral ECDH P-256 key exchange with the receiver and combines it with a 256-bit random key stored strictly in the URL #fragment via HKDF-SHA256. Every file chunk is then encrypted with AES-256-GCM and a unique 96-bit nonce.",
            "Do I need to create an account?" to
                "Never. Both sending and receiving require zero registration, zero email addresses, and zero cloud storage accounts.",
            "Are encryption keys ever sent to servers?" to
                "No. The 256-bit session key lives exclusively in the URI #fragment (after '#'), which web browsers and signaling protocols never transmit to servers or record in access logs.",
            "How are large files and entire folders handled?" to
                "SharePizza streams files directly from Android Storage Access Framework (SAF) in configurable 64 KB – 512 KB chunks with backpressure ACKs, so large videos and folders never load entirely into RAM.",
            "Why does it ask before downloading?" to
                "For your safety, receivers always inspect the decrypted file list, sizes, and sender device first and must explicitly tap Accept & Download before any file is written to Downloads/SharePizza.",
            "What happens behind strict firewalls or NAT?" to
                "SharePizza probes Google STUN servers to discover your public reflexive address and supports direct LAN/Wi-Fi P2P as well as optional encrypted WSS/TURN relay configuration in Security Settings. Relays only ever see AES-256-GCM ciphertext."
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(faqs) { (question, answer) ->
                var expanded by remember { mutableStateOf(false) }
                GlassCard(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = question,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = ext.accentPurple
                        )
                    }
                    AnimatedVisibility(visible = expanded) {
                        Text(
                            text = answer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AboutScreen() {
    val ext = LocalSharePizzaColors.current

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GlassCard(accentBorder = ext.accentPurple, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_sharepizza_art_1797172061635),
                            contentDescription = "SharePizza Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, ext.glassBorder, RoundedCornerShape(16.dp))
                        )
                        Column {
                            Text("SharePizza", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "v1.0 • End-to-End Encrypted P2P Sharing",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ext.accentBlue
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Inspired by FilePizza's direct peer-to-peer simplicity, SharePizza elevates mobile & cross-device file sharing with authenticated AES-256-GCM streaming, ECDH P-256 handshakes, SHA-256 file verification, instant QR pairing, sender approval gates, and bilingual English & Hindi support.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Devices, contentDescription = null, tint = ext.accentOrange)
                        Text("Supported Formats & Protocol Stack", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "• Media: JPG, PNG, WEBP, GIF, SVG, MP4, MKV, MOV, WEBM, MP3, WAV, FLAC, AAC\n" +
                            "• Work & Code: PDF, DOCX, TXT, XLSX, PPTX, ZIP, RAR, 7Z, HTML, CSS, JS, JSON, PY, APK & any binary file\n" +
                            "• Transport: Direct P2P TCP Chunk Streaming + RFC 5389 STUN + Optional WSS Signaling\n" +
                            "• Crypto: ECDH P-256 + HKDF-SHA256 + AES-256-GCM + PBKDF2-SHA256 + SHA-256",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun NotFoundScreen(
    reason: String?,
    onBackHome: () -> Unit,
    onScanQr: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ext = LocalSharePizzaColors.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            accentBorder = ext.dangerRose,
            modifier = Modifier.widthIn(max = 480.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = "404 Not Found",
                    tint = ext.dangerRose,
                    modifier = Modifier.size(56.dp)
                )
                Text(
                    text = strings.notFoundTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = reason ?: strings.notFoundSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                GradientActionButton(
                    text = strings.scanQrCta,
                    icon = Icons.Default.QrCodeScanner,
                    onClick = onScanQr,
                    testTagName = "notfound_scan_qr_btn"
                )
                OutlinedButton(
                    onClick = onBackHome,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("notfound_home_btn")
                ) {
                    Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.backHome)
                }
            }
        }
    }
}
