package com.example.p2p

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.crypto.CryptoEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real, streaming, end-to-end encrypted Peer-to-Peer file transfer engine.
 *
 * Wire Frame Format:
 *   [1 byte frameType][4 bytes payloadLength][payloadBytes]
 *
 * Cryptographic Protocol:
 * 1. Receiver connects and sends HELLO (deviceName + ephemeral ECDH P-256 public key).
 * 2. Sender generates ephemeral ECDH P-256 keypair, computes ECDH shared secret,
 *    derives AES-256-GCM key via HKDF-SHA256(sharedSecret || fragmentSecret, roomId),
 *    and replies with HANDSHAKE_REPLY (senderPubKey + passwordSalt + encrypted SessionManifest).
 * 3. Receiver computes identical AES-256-GCM key, decrypts manifest, and displays file list
 *    for explicit user consent (never auto-downloads).
 * 4. On user Accept, receiver sends ACCEPT_TRANSFER (with PBKDF2 password proof if required).
 * 5. If sender approval is enabled, sender approves/declines in real time.
 * 6. Sender streams file chunks from ContentResolver in configured chunk sizes (never loads whole
 *    file into RAM), encrypting each chunk with AES-256-GCM + unique 96-bit nonce + AAD,
 *    tracking streaming SHA-256 and handling backpressure ACKs, Pause/Resume, and Cancel.
 * 7. Sender transmits encrypted FILE_DONE containing SHA-256 hex; receiver verifies SHA-256
 *    matches byte-for-byte before finalizing the saved file in Downloads/SharePizza.
 */
class P2PTransferEngine(
    private val context: Context,
    private val onTransferHistoryRecord: suspend (TransferHistoryRecordInput) -> Unit
) {

    companion object {
        private const val FRAME_HELLO: Byte = 1
        private const val FRAME_HANDSHAKE_REPLY: Byte = 2
        private const val FRAME_ACCEPT: Byte = 3
        private const val FRAME_DECLINE: Byte = 4
        private const val FRAME_APPROVAL_RESULT: Byte = 5
        private const val FRAME_CHUNK: Byte = 6
        private const val FRAME_ACK: Byte = 7
        private const val FRAME_FILE_DONE: Byte = 8
        private const val FRAME_TRANSFER_DONE: Byte = 9
        private const val FRAME_ERROR: Byte = 10
        private const val MAX_FRAME_BYTES = 8 * 1024 * 1024 // 8 MB safety cap
    }

    @Serializable
    private data class HelloPayload(
        val deviceName: String,
        val ecdhPublicKeyB64: String
    )

    @Serializable
    private data class HandshakeReplyPayload(
        val senderDeviceName: String,
        val ecdhPublicKeyB64: String,
        val passwordRequired: Boolean,
        val passwordSaltB64: String,
        val encryptedManifestB64: String
    )

    @Serializable
    private data class SessionManifest(
        val roomId: String,
        val expiresAtMs: Long,
        val chunkSizeKb: Int,
        val files: List<RemoteFileDescriptor>
    )

    @Serializable
    private data class AcceptPayload(
        val passwordProofB64: String = ""
    )

    @Serializable
    private data class ApprovalResultPayload(
        val approved: Boolean,
        val message: String = ""
    )

    @Serializable
    private data class FileDonePayload(
        val fileIndex: Int,
        val fileName: String,
        val sha256Hex: String,
        val totalBytes: Long
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val signalingClient = SignalingClient()

    private var serverSocket: ServerSocket? = null
    private var acceptLoopJob: Job? = null
    private var activeSessionFragmentSecret: ByteArray? = null
    private var activeSessionPasswordSalt: ByteArray? = null

    private val approvalGates = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val activeReceiverCounter = AtomicInteger(0)
    private val completedDownloadCounter = AtomicInteger(0)

    // Live transfer controls
    private val isPaused = AtomicBoolean(false)
    private val isCancelled = AtomicBoolean(false)

    // Held open between Receiver Inspect -> Receiver Accept so user sees files first!
    private var pendingReceiverSocket: Socket? = null
    private var pendingReceiverInput: DataInputStream? = null
    private var pendingReceiverOutput: DataOutputStream? = null
    private var pendingReceiverAesKey: ByteArray? = null
    private var pendingReceiverPasswordSalt: ByteArray? = null
    private var pendingInspectedSession: InspectedRemoteSession? = null

    private val _activeShareSession = MutableStateFlow<ActiveShareSession?>(null)
    val activeShareSession: StateFlow<ActiveShareSession?> = _activeShareSession.asStateFlow()

    private val _inspectedSession = MutableStateFlow<InspectedRemoteSession?>(null)
    val inspectedSession: StateFlow<InspectedRemoteSession?> = _inspectedSession.asStateFlow()

    private val _transferState = MutableStateFlow(ActiveTransferState())
    val transferState: StateFlow<ActiveTransferState> = _transferState.asStateFlow()

    // ==================== SENDER HOSTING ====================

    suspend fun startHostingSession(
        files: List<SelectedFileItem>,
        config: ShareSessionConfig,
        senderDeviceName: String
    ): ActiveShareSession = withContext(Dispatchers.IO) {
        stopHostingSession()

        val roomId = CryptoEngine.generateRoomId()
        val fragmentSecret = CryptoEngine.generateMasterSecretBytes()
        val passwordSalt = CryptoEngine.generateSalt(16)
        activeSessionFragmentSecret = fragmentSecret
        activeSessionPasswordSalt = passwordSalt

        val server = ServerSocket(0).apply { reuseAddress = true }
        serverSocket = server
        val port = server.localPort

        val probe = StunClient.probeNetwork()
        val now = System.currentTimeMillis()
        val expiresAt = now + config.expiryMinutes * 60_000L

        if (config.signalingUrl.startsWith("wss://", ignoreCase = true)) {
            signalingClient.connect(
                wssUrl = config.signalingUrl,
                roomId = roomId,
                role = "sender",
                publicEndpoint = probe.publicEndpoint
            )
        }

        val shareUrl = ShareLinkCodec.buildShareUrl(
            roomId = roomId,
            fragmentKeyBytes = fragmentSecret,
            directHost = probe.localIpv4,
            directPort = port,
            signalingUrl = config.signalingUrl.takeIf { it.startsWith("wss://", ignoreCase = true) }
        )

        activeReceiverCounter.set(0)
        completedDownloadCounter.set(0)
        isPaused.set(false)
        isCancelled.set(false)

        val session = ActiveShareSession(
            roomId = roomId,
            shareUrl = shareUrl,
            localIp = probe.localIpv4,
            localPort = port,
            publicEndpoint = probe.publicEndpoint,
            stunReachable = probe.stunReachable,
            signalingConnected = signalingClient.isConnected.value,
            createdAtMs = now,
            expiresAtMs = expiresAt,
            config = config,
            files = files
        )
        _activeShareSession.value = session

        acceptLoopJob = scope.launch {
            while (isActive && !server.isClosed) {
                try {
                    val clientSocket = server.accept()
                    val currentSession = _activeShareSession.value ?: break
                    if (System.currentTimeMillis() > currentSession.expiresAtMs) {
                        sendErrorAndClose(clientSocket, "This SharePizza session has expired.")
                        continue
                    }
                    if (currentSession.config.oneTimeDownload && completedDownloadCounter.get() >= 1) {
                        sendErrorAndClose(clientSocket, "One-time download limit has already been reached.")
                        continue
                    }
                    if (activeReceiverCounter.get() >= currentSession.config.maxReceivers) {
                        sendErrorAndClose(clientSocket, "Maximum number of concurrent receivers (${currentSession.config.maxReceivers}) reached.")
                        continue
                    }
                    launch {
                        handleSenderPeer(
                            clientSocket = clientSocket,
                            session = currentSession,
                            fragmentSecret = fragmentSecret,
                            passwordSalt = passwordSalt,
                            senderDeviceName = senderDeviceName
                        )
                    }
                } catch (_: Exception) {
                    if (server.isClosed) break
                }
            }
        }

        session
    }

    fun respondToPeerApproval(peerId: String, approved: Boolean) {
        approvalGates.remove(peerId)?.complete(approved)
        _activeShareSession.update { session ->
            session?.copy(
                pendingApprovals = session.pendingApprovals.filterNot { it.peerId == peerId }
            )
        }
    }

    fun stopHostingSession() {
        acceptLoopJob?.cancel()
        acceptLoopJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        signalingClient.disconnect()
        approvalGates.values.forEach { it.complete(false) }
        approvalGates.clear()
        activeSessionFragmentSecret = null
        activeSessionPasswordSalt = null
        _activeShareSession.value = null
    }

    private suspend fun handleSenderPeer(
        clientSocket: Socket,
        session: ActiveShareSession,
        fragmentSecret: ByteArray,
        passwordSalt: ByteArray,
        senderDeviceName: String
    ) {
        val peerId = UUID.randomUUID().toString()
        val remoteIp = clientSocket.inetAddress?.hostAddress ?: "Peer"
        val connectionType = if (remoteIp == "127.0.0.1" || remoteIp == session.localIp) {
            ConnectionType.LOOPBACK_LOCAL
        } else {
            ConnectionType.DIRECT_P2P
        }

        activeReceiverCounter.incrementAndGet()
        updateActiveSessionCounts()

        try {
            clientSocket.tcpNoDelay = true
            clientSocket.soTimeout = 120_000
            val input = DataInputStream(BufferedInputStream(clientSocket.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(clientSocket.getOutputStream()))

            // 1. Read HELLO
            val (type, payload) = readFrame(input)
            if (type != FRAME_HELLO) {
                writeFrame(output, FRAME_ERROR, "Invalid protocol handshake.".toByteArray())
                return
            }
            val hello = json.decodeFromString<HelloPayload>(payload.toString(Charsets.UTF_8))

            // 2. ECDH P-256 + HKDF-SHA256 key derivation
            val senderKeyPair = CryptoEngine.generateEcdhKeyPair()
            val remotePubBytes = CryptoEngine.decodeUrlSafeBase64(hello.ecdhPublicKeyB64)
            val sharedSecret = CryptoEngine.deriveEcdhSharedSecret(senderKeyPair, remotePubBytes)
            val aesKey = CryptoEngine.deriveSessionAesKey(sharedSecret, fragmentSecret, session.roomId)

            val manifest = SessionManifest(
                roomId = session.roomId,
                expiresAtMs = session.expiresAtMs,
                chunkSizeKb = session.config.chunkSizeKb,
                files = session.files.map {
                    RemoteFileDescriptor(
                        name = it.name,
                        relativePath = it.relativePath,
                        sizeBytes = it.sizeBytes,
                        mimeType = it.mimeType
                    )
                }
            )
            val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
            val encryptedManifest = CryptoEngine.encryptAesGcm(
                keyBytes = aesKey,
                plaintext = manifestBytes,
                aad = "MANIFEST|${session.roomId}".toByteArray(Charsets.UTF_8)
            )

            val reply = HandshakeReplyPayload(
                senderDeviceName = senderDeviceName,
                ecdhPublicKeyB64 = CryptoEngine.encodeUrlSafeBase64(senderKeyPair.public.encoded),
                passwordRequired = session.config.passwordEnabled && session.config.password.isNotEmpty(),
                passwordSaltB64 = CryptoEngine.encodeUrlSafeBase64(passwordSalt),
                encryptedManifestB64 = CryptoEngine.encodeUrlSafeBase64(encryptedManifest)
            )
            writeFrame(output, FRAME_HANDSHAKE_REPLY, json.encodeToString(reply).toByteArray(Charsets.UTF_8))

            // 3. Wait for receiver's explicit Accept / Decline
            val (decisionType, decisionPayload) = readFrame(input)
            if (decisionType == FRAME_DECLINE) {
                return
            }
            if (decisionType != FRAME_ACCEPT) {
                writeFrame(output, FRAME_ERROR, "Unexpected decision frame.".toByteArray())
                return
            }

            // Decrypt Accept payload
            val decryptedAccept = CryptoEngine.decryptAesGcm(
                keyBytes = aesKey,
                packed = decisionPayload,
                aad = "ACCEPT|${session.roomId}".toByteArray(Charsets.UTF_8)
            )
            val acceptObj = json.decodeFromString<AcceptPayload>(decryptedAccept.toString(Charsets.UTF_8))

            // 4. Verify Password Proof (if password protection enabled)
            if (session.config.passwordEnabled && session.config.password.isNotEmpty()) {
                val expectedProof = CryptoEngine.derivePasswordProof(
                    password = session.config.password,
                    salt = passwordSalt,
                    roomId = session.roomId
                )
                val providedProof = try {
                    CryptoEngine.decodeUrlSafeBase64(acceptObj.passwordProofB64)
                } catch (_: Exception) {
                    ByteArray(0)
                }
                if (!CryptoEngine.constantTimeEquals(expectedProof, providedProof)) {
                    val deny = ApprovalResultPayload(false, "Incorrect session password.")
                    val encDeny = CryptoEngine.encryptAesGcm(
                        aesKey,
                        json.encodeToString(deny).toByteArray(Charsets.UTF_8),
                        "APPROVAL|${session.roomId}".toByteArray(Charsets.UTF_8)
                    )
                    writeFrame(output, FRAME_APPROVAL_RESULT, encDeny)
                    return
                }
            }

            // 5. Sender Approval Gate (if enabled)
            if (session.config.requireSenderApproval) {
                val gate = CompletableDeferred<Boolean>()
                approvalGates[peerId] = gate
                _activeShareSession.update { current ->
                    current?.copy(
                        pendingApprovals = current.pendingApprovals + IncomingPeerRequest(
                            peerId = peerId,
                            deviceName = hello.deviceName,
                            remoteAddress = remoteIp
                        )
                    )
                }
                val approved = gate.await()
                if (!approved) {
                    val deny = ApprovalResultPayload(false, "Sender declined the transfer request.")
                    val encDeny = CryptoEngine.encryptAesGcm(
                        aesKey,
                        json.encodeToString(deny).toByteArray(Charsets.UTF_8),
                        "APPROVAL|${session.roomId}".toByteArray(Charsets.UTF_8)
                    )
                    writeFrame(output, FRAME_APPROVAL_RESULT, encDeny)
                    return
                }
            }

            // Send Approval OK
            val approvePayload = ApprovalResultPayload(true, "Approved")
            val encApprove = CryptoEngine.encryptAesGcm(
                aesKey,
                json.encodeToString(approvePayload).toByteArray(Charsets.UTF_8),
                "APPROVAL|${session.roomId}".toByteArray(Charsets.UTF_8)
            )
            writeFrame(output, FRAME_APPROVAL_RESULT, encApprove)

            // 6. Stream encrypted chunks
            val startedAt = System.currentTimeMillis()
            val totalSize = session.totalSizeBytes
            isPaused.set(false)
            isCancelled.set(false)

            // Only overwrite transferState for SEND if not currently running a loopback RECEIVE on same device
            val updateSendState = connectionType != ConnectionType.LOOPBACK_LOCAL
            if (updateSendState) {
                _transferState.value = ActiveTransferState(
                    transferId = peerId,
                    roomId = session.roomId,
                    direction = TransferDirection.SEND,
                    senderDevice = senderDeviceName,
                    receiverDevice = hello.deviceName,
                    connectionType = connectionType,
                    status = TransferStatus.TRANSFERRING,
                    totalFiles = session.files.size,
                    totalBytes = totalSize,
                    startedAtMs = startedAt
                )
            }

            val chunkSizeBytes = (session.config.chunkSizeKb * 1024).coerceIn(32 * 1024, 512 * 1024)
            val buffer = ByteArray(chunkSizeBytes)
            var totalSent = 0L
            var chunksSent = 0L
            val hashes = mutableMapOf<String, String>()
            var lastSpeedSampleMs = startedAt
            var bytesAtLastSample = 0L

            for ((fileIndex, fileItem) in session.files.withIndex()) {
                val digest = CryptoEngine.newSha256Digest()
                var fileSent = 0L
                var chunkIndex = 0L

                val stream = context.contentResolver.openInputStream(fileItem.uri)
                    ?: throw IllegalStateException("Unable to open file: ${fileItem.name}")

                stream.use { inputStream ->
                    while (true) {
                        if (isCancelled.get()) {
                            writeFrame(output, FRAME_ERROR, "Transfer cancelled by sender.".toByteArray())
                            if (updateSendState) {
                                _transferState.update { it.copy(status = TransferStatus.CANCELLED) }
                            }
                            return
                        }
                        while (isPaused.get() && !isCancelled.get()) {
                            if (updateSendState) {
                                _transferState.update { it.copy(status = TransferStatus.PAUSED, speedBytesPerSec = 0L) }
                            }
                            delay(150)
                        }

                        val bytesRead = inputStream.read(buffer)
                        if (bytesRead <= 0) break

                        val plainChunk = if (bytesRead == buffer.size) buffer else buffer.copyOf(bytesRead)
                        digest.update(plainChunk)

                        val aad = CryptoEngine.buildChunkAad(session.roomId, fileIndex, chunkIndex)
                        val encryptedChunk = CryptoEngine.encryptAesGcm(aesKey, plainChunk, aad)

                        // Frame payload: [4B fileIndex][8B chunkIndex][encryptedBytes]
                        val frameOut = ByteArray(12 + encryptedChunk.size)
                        putIntBE(frameOut, 0, fileIndex)
                        putLongBE(frameOut, 4, chunkIndex)
                        System.arraycopy(encryptedChunk, 0, frameOut, 12, encryptedChunk.size)
                        writeFrame(output, FRAME_CHUNK, frameOut)

                        fileSent += bytesRead
                        totalSent += bytesRead
                        chunkIndex++
                        chunksSent++

                        // Backpressure window: await ACK every 4 chunks
                        if (chunkIndex % 4L == 0L) {
                            val (ackType, _) = readFrame(input)
                            if (ackType != FRAME_ACK) {
                                throw IllegalStateException("Transfer interrupted by receiver.")
                            }
                        }

                        val nowMs = System.currentTimeMillis()
                        if (updateSendState && nowMs - lastSpeedSampleMs >= 200) {
                            val deltaMs = (nowMs - lastSpeedSampleMs).coerceAtLeast(1L)
                            val deltaBytes = totalSent - bytesAtLastSample
                            val speed = (deltaBytes * 1000L) / deltaMs
                            val remaining = (totalSize - totalSent).coerceAtLeast(0L)
                            val eta = if (speed > 0) remaining / speed else 0L
                            lastSpeedSampleMs = nowMs
                            bytesAtLastSample = totalSent

                            _transferState.update {
                                it.copy(
                                    status = TransferStatus.TRANSFERRING,
                                    currentFileIndex = fileIndex,
                                    currentFileName = fileItem.name,
                                    currentFileBytes = fileSent,
                                    currentFileTotalBytes = fileItem.sizeBytes,
                                    totalBytesTransferred = totalSent,
                                    speedBytesPerSec = speed,
                                    etaSeconds = eta,
                                    chunksProcessed = chunksSent
                                )
                            }
                        }
                    }
                }

                val shaHex = CryptoEngine.toHex(digest.digest())
                hashes[fileItem.name] = shaHex

                val fileDone = FileDonePayload(
                    fileIndex = fileIndex,
                    fileName = fileItem.name,
                    sha256Hex = shaHex,
                    totalBytes = fileSent
                )
                val encDone = CryptoEngine.encryptAesGcm(
                    aesKey,
                    json.encodeToString(fileDone).toByteArray(Charsets.UTF_8),
                    "FILEDONE|${session.roomId}|$fileIndex".toByteArray(Charsets.UTF_8)
                )
                writeFrame(output, FRAME_FILE_DONE, encDone)
            }

            writeFrame(output, FRAME_TRANSFER_DONE, byteArrayOf(1))
            completedDownloadCounter.incrementAndGet()
            updateActiveSessionCounts()

            val finishedAt = System.currentTimeMillis()
            if (updateSendState) {
                _transferState.update {
                    it.copy(
                        status = TransferStatus.COMPLETED,
                        totalBytesTransferred = totalSent,
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L,
                        verifiedHashes = hashes,
                        finishedAtMs = finishedAt
                    )
                }
                onTransferHistoryRecord(
                    TransferHistoryRecordInput(
                        roomId = session.roomId,
                        direction = TransferDirection.SEND,
                        fileSummary = buildFileSummary(session.files.map { it.name }),
                        fileCount = session.files.size,
                        totalBytes = totalSent,
                        peerDeviceName = hello.deviceName,
                        connectionType = connectionType,
                        status = TransferStatus.COMPLETED,
                        sha256Preview = hashes.values.firstOrNull().orEmpty(),
                        timestampMs = finishedAt
                    )
                )
            }

            if (session.config.oneTimeDownload) {
                // Close hosting session after one-time download completes
                scope.launch {
                    delay(500)
                    stopHostingSession()
                }
            }
        } catch (e: Exception) {
            if (connectionType != ConnectionType.LOOPBACK_LOCAL) {
                _transferState.update {
                    if (it.direction == TransferDirection.SEND && it.status == TransferStatus.TRANSFERRING) {
                        it.copy(status = TransferStatus.FAILED, errorMessage = e.message ?: "Peer disconnected")
                    } else it
                }
            }
        } finally {
            approvalGates.remove(peerId)?.complete(false)
            _activeShareSession.update { s ->
                s?.copy(pendingApprovals = s.pendingApprovals.filterNot { it.peerId == peerId })
            }
            activeReceiverCounter.decrementAndGet().coerceAtLeast(0)
            updateActiveSessionCounts()
            try {
                clientSocket.close()
            } catch (_: Exception) {
            }
        }
    }

    // ==================== RECEIVER INSPECTION & DOWNLOAD ====================

    /**
     * Connects to the sender, performs real ECDH P-256 + HKDF-SHA256 handshake,
     * decrypts the session manifest, and pauses for explicit receiver consent.
     */
    suspend fun inspectShareLink(
        parsedLink: ParsedShareLink,
        receiverDeviceName: String
    ): Result<InspectedRemoteSession> = withContext(Dispatchers.IO) {
        closePendingReceiverSocket()

        val targetHost = parsedLink.directHost
            ?: return@withContext Result.failure(
                IllegalStateException("No reachable direct peer endpoint in link. Ensure both devices share a network or configure a WSS signaling server.")
            )
        val targetPort = parsedLink.directPort
            ?: return@withContext Result.failure(IllegalStateException("Missing peer port in SharePizza link."))

        try {
            val socket = Socket()
            socket.connect(InetSocketAddress(targetHost, targetPort), 8000)
            socket.tcpNoDelay = true
            socket.soTimeout = 120_000

            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

            // 1. Generate ephemeral ECDH P-256 keypair and send HELLO
            val receiverKeyPair = CryptoEngine.generateEcdhKeyPair()
            val hello = HelloPayload(
                deviceName = receiverDeviceName,
                ecdhPublicKeyB64 = CryptoEngine.encodeUrlSafeBase64(receiverKeyPair.public.encoded)
            )
            writeFrame(output, FRAME_HELLO, json.encodeToString(hello).toByteArray(Charsets.UTF_8))

            // 2. Receive HANDSHAKE_REPLY
            val (replyType, replyPayload) = readFrame(input)
            if (replyType == FRAME_ERROR) {
                socket.close()
                return@withContext Result.failure(IllegalStateException(replyPayload.toString(Charsets.UTF_8)))
            }
            if (replyType != FRAME_HANDSHAKE_REPLY) {
                socket.close()
                return@withContext Result.failure(IllegalStateException("Unexpected handshake response from sender."))
            }

            val reply = json.decodeFromString<HandshakeReplyPayload>(replyPayload.toString(Charsets.UTF_8))
            val senderPubBytes = CryptoEngine.decodeUrlSafeBase64(reply.ecdhPublicKeyB64)
            val sharedSecret = CryptoEngine.deriveEcdhSharedSecret(receiverKeyPair, senderPubBytes)
            val aesKey = CryptoEngine.deriveSessionAesKey(
                ecdhSharedSecret = sharedSecret,
                fragmentSecret = parsedLink.fragmentKeyBytes,
                roomId = parsedLink.roomId
            )

            // 3. Decrypt manifest using AES-256-GCM (verifies out-of-band fragment key!)
            val encryptedManifest = CryptoEngine.decodeUrlSafeBase64(reply.encryptedManifestB64)
            val manifestBytes = CryptoEngine.decryptAesGcm(
                keyBytes = aesKey,
                packed = encryptedManifest,
                aad = "MANIFEST|${parsedLink.roomId}".toByteArray(Charsets.UTF_8)
            )
            val manifest = json.decodeFromString<SessionManifest>(manifestBytes.toString(Charsets.UTF_8))

            if (System.currentTimeMillis() > manifest.expiresAtMs) {
                socket.close()
                return@withContext Result.failure(IllegalStateException("This sharing link has expired."))
            }

            val localIp = StunClient.findLocalIpv4Address()
            val connType = if (targetHost == "127.0.0.1" || targetHost == localIp) {
                ConnectionType.LOOPBACK_LOCAL
            } else {
                ConnectionType.DIRECT_P2P
            }

            val inspected = InspectedRemoteSession(
                roomId = manifest.roomId,
                parsedLink = parsedLink,
                senderDeviceName = reply.senderDeviceName,
                files = manifest.files,
                passwordRequired = reply.passwordRequired,
                expiresAtMs = manifest.expiresAtMs,
                connectionType = connType
            )

            pendingReceiverSocket = socket
            pendingReceiverInput = input
            pendingReceiverOutput = output
            pendingReceiverAesKey = aesKey
            pendingReceiverPasswordSalt = CryptoEngine.decodeUrlSafeBase64(reply.passwordSaltB64)
            pendingInspectedSession = inspected
            _inspectedSession.value = inspected

            Result.success(inspected)
        } catch (e: Exception) {
            closePendingReceiverSocket()
            Result.failure(
                IllegalStateException(
                    when {
                        e is javax.crypto.AEADBadTagException -> "Encryption key mismatch. Verify you copied the complete link including the #key fragment."
                        e.message?.contains("ECONNREFUSED", true) == true -> "Sender session is no longer active or unreachable at $targetHost:$targetPort."
                        else -> e.message ?: "Failed to connect to sender peer."
                    }
                )
            )
        }
    }

    fun declineInspectedSession() {
        scope.launch {
            try {
                pendingReceiverOutput?.let { writeFrame(it, FRAME_DECLINE, byteArrayOf(0)) }
            } catch (_: Exception) {
            } finally {
                closePendingReceiverSocket()
                _inspectedSession.value = null
            }
        }
    }

    /**
     * Begins real encrypted download after receiver explicitly clicks Accept.
     */
    fun acceptAndDownload(password: String, receiverDeviceName: String) {
        val inspected = pendingInspectedSession ?: return
        val socket = pendingReceiverSocket ?: return
        val input = pendingReceiverInput ?: return
        val output = pendingReceiverOutput ?: return
        val aesKey = pendingReceiverAesKey ?: return
        val passwordSalt = pendingReceiverPasswordSalt ?: ByteArray(0)

        scope.launch {
            val transferId = UUID.randomUUID().toString()
            val startedAt = System.currentTimeMillis()
            isPaused.set(false)
            isCancelled.set(false)

            _transferState.value = ActiveTransferState(
                transferId = transferId,
                roomId = inspected.roomId,
                direction = TransferDirection.RECEIVE,
                senderDevice = inspected.senderDeviceName,
                receiverDevice = receiverDeviceName,
                connectionType = inspected.connectionType,
                status = TransferStatus.AWAITING_APPROVAL,
                totalFiles = inspected.files.size,
                totalBytes = inspected.totalSizeBytes,
                startedAtMs = startedAt,
                lastShareLink = inspected.parsedLink.rawUrl
            )

            try {
                // 1. Send encrypted ACCEPT with PBKDF2 password proof (if needed)
                val proofB64 = if (inspected.passwordRequired) {
                    val proof = CryptoEngine.derivePasswordProof(password, passwordSalt, inspected.roomId)
                    CryptoEngine.encodeUrlSafeBase64(proof)
                } else ""

                val acceptJson = json.encodeToString(AcceptPayload(proofB64)).toByteArray(Charsets.UTF_8)
                val encAccept = CryptoEngine.encryptAesGcm(
                    aesKey,
                    acceptJson,
                    "ACCEPT|${inspected.roomId}".toByteArray(Charsets.UTF_8)
                )
                writeFrame(output, FRAME_ACCEPT, encAccept)

                // 2. Await sender approval & password check result
                val (approvalType, approvalPayload) = readFrame(input)
                if (approvalType == FRAME_ERROR) {
                    throw IllegalStateException(approvalPayload.toString(Charsets.UTF_8))
                }
                if (approvalType != FRAME_APPROVAL_RESULT) {
                    throw IllegalStateException("Unexpected approval response from sender.")
                }
                val decryptedApproval = CryptoEngine.decryptAesGcm(
                    aesKey,
                    approvalPayload,
                    "APPROVAL|${inspected.roomId}".toByteArray(Charsets.UTF_8)
                )
                val approvalObj = json.decodeFromString<ApprovalResultPayload>(decryptedApproval.toString(Charsets.UTF_8))
                if (!approvalObj.approved) {
                    _transferState.update {
                        it.copy(
                            status = TransferStatus.DECLINED,
                            errorMessage = approvalObj.message.ifBlank { "Transfer was declined." }
                        )
                    }
                    return@launch
                }

                // 3. Receive and decrypt chunk stream file by file
                _transferState.update { it.copy(status = TransferStatus.TRANSFERRING) }

                val savedFiles = mutableListOf<SavedReceivedFile>()
                val verifiedHashes = mutableMapOf<String, String>()
                var totalReceived = 0L
                var chunksReceived = 0L
                var lastSampleMs = System.currentTimeMillis()
                var bytesAtLastSample = 0L

                var currentFileIdx = -1
                var currentOut: OutputStream? = null
                var currentUri: Uri? = null
                var currentLocation = ""
                var currentDigest = CryptoEngine.newSha256Digest()
                var currentFileBytes = 0L
                var expectedChunkIdx = 0L

                try {
                    loop@ while (true) {
                        if (isCancelled.get()) {
                            writeFrame(output, FRAME_ERROR, "Cancelled by receiver".toByteArray())
                            _transferState.update { it.copy(status = TransferStatus.CANCELLED) }
                            return@launch
                        }
                        while (isPaused.get() && !isCancelled.get()) {
                            _transferState.update { it.copy(status = TransferStatus.PAUSED, speedBytesPerSec = 0L) }
                            delay(150)
                        }

                        val (frameType, frameData) = readFrame(input)
                        when (frameType) {
                            FRAME_CHUNK -> {
                                val fileIdx = getIntBE(frameData, 0)
                                val chunkIdx = getLongBE(frameData, 4)
                                val encryptedChunk = frameData.copyOfRange(12, frameData.size)

                                if (fileIdx != currentFileIdx) {
                                    currentOut?.flush()
                                    currentOut?.close()
                                    val desc = inspected.files.getOrNull(fileIdx)
                                        ?: throw IllegalStateException("Invalid file index $fileIdx")
                                    val sink = openOutputSink(desc.name, desc.mimeType)
                                    currentFileIdx = fileIdx
                                    currentOut = sink.outputStream
                                    currentUri = sink.uri
                                    currentLocation = sink.displayLocation
                                    currentDigest = CryptoEngine.newSha256Digest()
                                    currentFileBytes = 0L
                                    expectedChunkIdx = 0L
                                }

                                if (chunkIdx != expectedChunkIdx) {
                                    throw IllegalStateException("Out-of-order chunk detected (expected $expectedChunkIdx, got $chunkIdx).")
                                }

                                val aad = CryptoEngine.buildChunkAad(inspected.roomId, fileIdx, chunkIdx)
                                val plainChunk = CryptoEngine.decryptAesGcm(aesKey, encryptedChunk, aad)

                                currentOut?.write(plainChunk)
                                currentDigest.update(plainChunk)
                                currentFileBytes += plainChunk.size
                                totalReceived += plainChunk.size
                                expectedChunkIdx++
                                chunksReceived++

                                if (expectedChunkIdx % 4L == 0L) {
                                    writeFrame(output, FRAME_ACK, byteArrayOf(1))
                                }

                                val nowMs = System.currentTimeMillis()
                                if (nowMs - lastSampleMs >= 180) {
                                    val deltaMs = (nowMs - lastSampleMs).coerceAtLeast(1L)
                                    val deltaBytes = totalReceived - bytesAtLastSample
                                    val speed = (deltaBytes * 1000L) / deltaMs
                                    val remaining = (inspected.totalSizeBytes - totalReceived).coerceAtLeast(0L)
                                    val eta = if (speed > 0) remaining / speed else 0L
                                    lastSampleMs = nowMs
                                    bytesAtLastSample = totalReceived

                                    val desc = inspected.files[fileIdx]
                                    _transferState.update {
                                        it.copy(
                                            status = TransferStatus.TRANSFERRING,
                                            currentFileIndex = fileIdx,
                                            currentFileName = desc.name,
                                            currentFileBytes = currentFileBytes,
                                            currentFileTotalBytes = desc.sizeBytes,
                                            totalBytesTransferred = totalReceived,
                                            speedBytesPerSec = speed,
                                            etaSeconds = eta,
                                            chunksProcessed = chunksReceived
                                        )
                                    }
                                }
                            }

                            FRAME_FILE_DONE -> {
                                currentOut?.flush()
                                currentOut?.close()
                                currentOut = null

                                _transferState.update { it.copy(status = TransferStatus.VERIFYING) }

                                val descIdx = if (currentFileIdx >= 0) currentFileIdx else 0
                                val decDone = CryptoEngine.decryptAesGcm(
                                    aesKey,
                                    frameData,
                                    "FILEDONE|${inspected.roomId}|$descIdx".toByteArray(Charsets.UTF_8)
                                )
                                val doneObj = json.decodeFromString<FileDonePayload>(decDone.toString(Charsets.UTF_8))

                                // Handle empty 0-byte files gracefully
                                if (currentUri == null) {
                                    val desc = inspected.files[doneObj.fileIndex]
                                    val sink = openOutputSink(desc.name, desc.mimeType)
                                    sink.outputStream.close()
                                    currentUri = sink.uri
                                    currentLocation = sink.displayLocation
                                    currentDigest = CryptoEngine.newSha256Digest()
                                }

                                val localSha = CryptoEngine.toHex(currentDigest.digest())
                                val verified = localSha.equals(doneObj.sha256Hex, ignoreCase = true)
                                if (!verified) {
                                    throw IllegalStateException("SHA-256 integrity mismatch on ${doneObj.fileName}!")
                                }

                                val desc = inspected.files[doneObj.fileIndex]
                                finalizeOutputSink(currentUri!!)
                                verifiedHashes[desc.name] = localSha
                                savedFiles += SavedReceivedFile(
                                    name = FileMetadataHelper.sanitizeFilename(desc.name),
                                    sizeBytes = doneObj.totalBytes,
                                    mimeType = desc.mimeType,
                                    sha256Hex = localSha,
                                    verified = true,
                                    savedUri = currentUri!!,
                                    displayLocation = currentLocation
                                )
                                currentUri = null
                                currentFileIdx = -1
                            }

                            FRAME_TRANSFER_DONE -> {
                                break@loop
                            }

                            FRAME_ERROR -> {
                                throw IllegalStateException(frameData.toString(Charsets.UTF_8))
                            }
                        }
                    }
                } finally {
                    try {
                        currentOut?.close()
                    } catch (_: Exception) {
                    }
                }

                val finishedAt = System.currentTimeMillis()
                _transferState.update {
                    it.copy(
                        status = TransferStatus.COMPLETED,
                        totalBytesTransferred = totalReceived,
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L,
                        verifiedHashes = verifiedHashes,
                        savedFiles = savedFiles,
                        finishedAtMs = finishedAt
                    )
                }

                onTransferHistoryRecord(
                    TransferHistoryRecordInput(
                        roomId = inspected.roomId,
                        direction = TransferDirection.RECEIVE,
                        fileSummary = buildFileSummary(savedFiles.map { it.name }),
                        fileCount = savedFiles.size,
                        totalBytes = totalReceived,
                        peerDeviceName = inspected.senderDeviceName,
                        connectionType = inspected.connectionType,
                        status = TransferStatus.COMPLETED,
                        sha256Preview = verifiedHashes.values.firstOrNull().orEmpty(),
                        timestampMs = finishedAt
                    )
                )
            } catch (e: Exception) {
                val now = System.currentTimeMillis()
                _transferState.update {
                    it.copy(
                        status = TransferStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.message ?: "Connection interrupted during transfer.",
                        finishedAtMs = now
                    )
                }
                onTransferHistoryRecord(
                    TransferHistoryRecordInput(
                        roomId = inspected.roomId,
                        direction = TransferDirection.RECEIVE,
                        fileSummary = buildFileSummary(inspected.files.map { it.name }),
                        fileCount = inspected.files.size,
                        totalBytes = _transferState.value.totalBytesTransferred,
                        peerDeviceName = inspected.senderDeviceName,
                        connectionType = inspected.connectionType,
                        status = TransferStatus.FAILED,
                        sha256Preview = "",
                        timestampMs = now
                    )
                )
            } finally {
                closePendingReceiverSocket()
                _inspectedSession.value = null
            }
        }
    }

    fun pauseTransfer() {
        isPaused.set(true)
        _transferState.update {
            if (it.status == TransferStatus.TRANSFERRING) it.copy(status = TransferStatus.PAUSED, speedBytesPerSec = 0L)
            else it
        }
    }

    fun resumeTransfer() {
        isPaused.set(false)
        _transferState.update {
            if (it.status == TransferStatus.PAUSED) it.copy(status = TransferStatus.TRANSFERRING)
            else it
        }
    }

    fun cancelTransfer() {
        isCancelled.set(true)
        isPaused.set(false)
        closePendingReceiverSocket()
        _transferState.update { it.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0L) }
    }

    fun resetTransferState() {
        _transferState.value = ActiveTransferState()
    }

    private fun updateActiveSessionCounts() {
        _activeShareSession.update { s ->
            s?.copy(
                activeReceiversCount = activeReceiverCounter.get(),
                completedDownloadsCount = completedDownloadCounter.get()
            )
        }
    }

    private fun closePendingReceiverSocket() {
        try {
            pendingReceiverSocket?.close()
        } catch (_: Exception) {
        }
        pendingReceiverSocket = null
        pendingReceiverInput = null
        pendingReceiverOutput = null
        pendingReceiverAesKey = null
        pendingReceiverPasswordSalt = null
        pendingInspectedSession = null
    }

    // ==================== OUTPUT SINK (ZERO STORAGE PERMISSIONS) ====================

    private data class OutputSink(
        val outputStream: OutputStream,
        val uri: Uri,
        val displayLocation: String
    )

    private fun openOutputSink(rawName: String, mimeType: String): OutputSink {
        val safeName = FileMetadataHelper.sanitizeFilename(rawName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SharePizza")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                val stream = resolver.openOutputStream(uri)
                if (stream != null) {
                    return OutputSink(
                        outputStream = BufferedOutputStream(stream),
                        uri = uri,
                        displayLocation = "Downloads/SharePizza/$safeName"
                    )
                }
            }
        }

        // Fallback for API 24-28 or restricted MediaStore: confined app-private directory + FileProvider
        val dir = File(context.filesDir, "received").apply { mkdirs() }
        val file = File(dir, safeName)
        val canonicalBase = dir.canonicalPath + File.separator
        require(file.canonicalPath.startsWith(canonicalBase)) { "Invalid destination filename" }
        val providerUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return OutputSink(
            outputStream = BufferedOutputStream(FileOutputStream(file)),
            uri = providerUri,
            displayLocation = "SharePizza Vault/$safeName"
        )
    }

    private fun finalizeOutputSink(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content" &&
            uri.authority == MediaStore.AUTHORITY
        ) {
            try {
                val values = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                context.contentResolver.update(uri, values, null, null)
            } catch (_: Exception) {
            }
        }
    }

    // ==================== BINARY FRAMING HELPERS ====================

    private fun writeFrame(output: DataOutputStream, type: Byte, data: ByteArray) {
        output.writeByte(type.toInt())
        output.writeInt(data.size)
        if (data.isNotEmpty()) {
            output.write(data)
        }
        output.flush()
    }

    private fun readFrame(input: DataInputStream): Pair<Byte, ByteArray> {
        val type = input.readByte()
        val length = input.readInt()
        if (length < 0 || length > MAX_FRAME_BYTES) {
            throw IllegalStateException("Frame size out of safe bounds ($length bytes).")
        }
        val bytes = ByteArray(length)
        if (length > 0) {
            input.readFully(bytes)
        }
        return type to bytes
    }

    private fun sendErrorAndClose(socket: Socket, message: String) {
        try {
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            writeFrame(out, FRAME_ERROR, message.toByteArray(Charsets.UTF_8))
        } catch (_: Exception) {
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun putIntBE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value ushr 24).toByte()
        buf[offset + 1] = (value ushr 16).toByte()
        buf[offset + 2] = (value ushr 8).toByte()
        buf[offset + 3] = value.toByte()
    }

    private fun getIntBE(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)
    }

    private fun putLongBE(buf: ByteArray, offset: Int, value: Long) {
        for (i in 0..7) {
            buf[offset + i] = (value ushr (56 - i * 8)).toByte()
        }
    }

    private fun getLongBE(buf: ByteArray, offset: Int): Long {
        var result = 0L
        for (i in 0..7) {
            result = (result shl 8) or (buf[offset + i].toLong() and 0xFF)
        }
        return result
    }

    private fun buildFileSummary(names: List<String>): String {
        if (names.isEmpty()) return "No files"
        return if (names.size == 1) names.first() else "${names.first()} +${names.size - 1} more"
    }
}

data class TransferHistoryRecordInput(
    val roomId: String,
    val direction: TransferDirection,
    val fileSummary: String,
    val fileCount: Int,
    val totalBytes: Long,
    val peerDeviceName: String,
    val connectionType: ConnectionType,
    val status: TransferStatus,
    val sha256Preview: String,
    val timestampMs: Long
)
