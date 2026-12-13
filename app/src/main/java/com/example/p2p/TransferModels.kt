package com.example.p2p

import android.net.Uri
import kotlinx.serialization.Serializable

enum class FileCategory {
    IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, CODE, OTHER
}

data class SelectedFileItem(
    val id: String,
    val uri: Uri,
    val name: String,
    val relativePath: String = name,
    val sizeBytes: Long,
    val mimeType: String,
    val category: FileCategory
)

@Serializable
data class RemoteFileDescriptor(
    val name: String,
    val relativePath: String,
    val sizeBytes: Long,
    val mimeType: String
)

data class ShareSessionConfig(
    val passwordEnabled: Boolean = false,
    val password: String = "",
    val expiryMinutes: Int = 60,
    val oneTimeDownload: Boolean = false,
    val maxReceivers: Int = 5,
    val requireSenderApproval: Boolean = true,
    val chunkSizeKb: Int = 256,
    val signalingUrl: String = "",
    val turnRelayEnabled: Boolean = true
)

data class IncomingPeerRequest(
    val peerId: String,
    val deviceName: String,
    val remoteAddress: String,
    val requestedAtMs: Long = System.currentTimeMillis()
)

enum class ConnectionType {
    DIRECT_P2P,
    RELAYED_WSS_TURN,
    LOOPBACK_LOCAL
}

enum class TransferDirection {
    SEND,
    RECEIVE
}

enum class TransferStatus {
    IDLE,
    HOSTING,
    CONNECTING,
    AWAITING_PASSWORD,
    READY_TO_ACCEPT,
    AWAITING_APPROVAL,
    TRANSFERRING,
    PAUSED,
    VERIFYING,
    COMPLETED,
    FAILED,
    CANCELLED,
    DECLINED,
    EXPIRED
}

data class ActiveShareSession(
    val roomId: String,
    val shareUrl: String,
    val localIp: String,
    val localPort: Int,
    val publicEndpoint: String?,
    val stunReachable: Boolean,
    val signalingConnected: Boolean,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val config: ShareSessionConfig,
    val files: List<SelectedFileItem>,
    val pendingApprovals: List<IncomingPeerRequest> = emptyList(),
    val activeReceiversCount: Int = 0,
    val completedDownloadsCount: Int = 0
) {
    val totalSizeBytes: Long get() = files.sumOf { it.sizeBytes }
    val isExpired: Boolean get() = System.currentTimeMillis() > expiresAtMs
}

data class InspectedRemoteSession(
    val roomId: String,
    val parsedLink: ParsedShareLink,
    val senderDeviceName: String,
    val files: List<RemoteFileDescriptor>,
    val passwordRequired: Boolean,
    val expiresAtMs: Long,
    val connectionType: ConnectionType,
    val cipherSuite: String = "ECDH-P256 + HKDF-SHA256 + AES-256-GCM"
) {
    val totalSizeBytes: Long get() = files.sumOf { it.sizeBytes }
}

data class SavedReceivedFile(
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val sha256Hex: String,
    val verified: Boolean,
    val savedUri: Uri,
    val displayLocation: String
)

data class ActiveTransferState(
    val transferId: String = "",
    val roomId: String = "",
    val direction: TransferDirection = TransferDirection.SEND,
    val senderDevice: String = "",
    val receiverDevice: String = "",
    val connectionType: ConnectionType = ConnectionType.DIRECT_P2P,
    val status: TransferStatus = TransferStatus.IDLE,
    val totalFiles: Int = 0,
    val currentFileIndex: Int = 0,
    val currentFileName: String = "",
    val currentFileBytes: Long = 0L,
    val currentFileTotalBytes: Long = 0L,
    val totalBytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = 0L,
    val chunksProcessed: Long = 0L,
    val verifiedHashes: Map<String, String> = emptyMap(),
    val savedFiles: List<SavedReceivedFile> = emptyList(),
    val errorMessage: String? = null,
    val startedAtMs: Long = 0L,
    val finishedAtMs: Long = 0L,
    val lastShareLink: String? = null
) {
    val overallProgress: Float
        get() = if (totalBytes <= 0L) {
            if (status == TransferStatus.COMPLETED) 1f else 0f
        } else {
            (totalBytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        }

    val currentFileProgress: Float
        get() = if (currentFileTotalBytes <= 0L) 0f
        else (currentFileBytes.toFloat() / currentFileTotalBytes.toFloat()).coerceIn(0f, 1f)
}
