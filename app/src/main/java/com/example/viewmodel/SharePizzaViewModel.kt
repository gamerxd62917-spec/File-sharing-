package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SharePizzaDatabase
import com.example.data.TransferHistoryEntity
import com.example.data.TransferHistoryRepository
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.p2p.ActiveShareSession
import com.example.p2p.ActiveTransferState
import com.example.p2p.FileMetadataHelper
import com.example.p2p.InspectedRemoteSession
import com.example.p2p.P2PTransferEngine
import com.example.p2p.SelectedFileItem
import com.example.p2p.ShareLinkCodec
import com.example.p2p.ShareLinkParseResult
import com.example.p2p.ShareSessionConfig
import com.example.p2p.TransferHistoryRecordInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReceiveUiState(
    val linkInput: String = "",
    val isConnecting: Boolean = false,
    val passwordInput: String = "",
    val errorMessage: String? = null
)

class SharePizzaViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefsRepo = UserPreferencesRepository(appContext)
    private val historyRepo = TransferHistoryRepository(
        SharePizzaDatabase.getInstance(appContext).transferHistoryDao()
    )

    private val transferEngine = P2PTransferEngine(
        context = appContext,
        onTransferHistoryRecord = { input -> recordTransferHistory(input) }
    )

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    val transferHistory: StateFlow<List<TransferHistoryEntity>> = historyRepo.history.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val activeShareSession: StateFlow<ActiveShareSession?> = transferEngine.activeShareSession
    val inspectedSession: StateFlow<InspectedRemoteSession?> = transferEngine.inspectedSession
    val transferState: StateFlow<ActiveTransferState> = transferEngine.transferState

    private val _selectedFiles = MutableStateFlow<List<SelectedFileItem>>(emptyList())
    val selectedFiles: StateFlow<List<SelectedFileItem>> = _selectedFiles.asStateFlow()

    private val _sessionConfig = MutableStateFlow(ShareSessionConfig())
    val sessionConfig: StateFlow<ShareSessionConfig> = _sessionConfig.asStateFlow()

    private val _isStartingSession = MutableStateFlow(false)
    val isStartingSession: StateFlow<Boolean> = _isStartingSession.asStateFlow()

    private val _receiveUiState = MutableStateFlow(ReceiveUiState())
    val receiveUiState: StateFlow<ReceiveUiState> = _receiveUiState.asStateFlow()

    private val _invalidRouteReason = MutableStateFlow<String?>(null)
    val invalidRouteReason: StateFlow<String?> = _invalidRouteReason.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // ==================== PREFERENCES ====================

    fun toggleTheme() {
        viewModelScope.launch {
            prefsRepo.setDarkTheme(!preferences.value.isDarkTheme)
        }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (preferences.value.languageCode == "en") "hi" else "en"
            prefsRepo.setLanguage(next)
        }
    }

    fun updateDeviceName(name: String) {
        viewModelScope.launch { prefsRepo.setDeviceName(name) }
    }

    fun updateDefaultChunkSize(kb: Int) {
        viewModelScope.launch {
            prefsRepo.setChunkSizeKb(kb)
            _sessionConfig.update { it.copy(chunkSizeKb = kb) }
        }
    }

    fun updateSignalingUrl(url: String) {
        viewModelScope.launch {
            prefsRepo.setSignalingServerUrl(url)
            _sessionConfig.update { it.copy(signalingUrl = url.trim()) }
        }
    }

    // ==================== FILE & FOLDER SELECTION ====================

    fun addSelectedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val inspected = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    FileMetadataHelper.tryTakePersistableReadPermission(appContext.contentResolver, uri)
                    FileMetadataHelper.inspectSingleUri(appContext, uri)
                }
            }
            _selectedFiles.update { existing ->
                val existingUris = existing.map { it.uri }.toSet()
                existing + inspected.filterNot { it.uri in existingUris }
            }
        }
    }

    fun addFolderTree(treeUri: Uri) {
        viewModelScope.launch {
            val folderFiles = withContext(Dispatchers.IO) {
                FileMetadataHelper.tryTakePersistableReadPermission(appContext.contentResolver, treeUri)
                FileMetadataHelper.inspectFolderTree(appContext, treeUri)
            }
            if (folderFiles.isEmpty()) {
                postSnackbar("Selected folder is empty or unreadable.")
            } else {
                _selectedFiles.update { existing ->
                    val existingUris = existing.map { it.uri }.toSet()
                    existing + folderFiles.filterNot { it.uri in existingUris }
                }
                postSnackbar("Added ${folderFiles.size} file(s) from folder.")
            }
        }
    }

    fun removeSelectedFile(fileId: String) {
        _selectedFiles.update { list -> list.filterNot { it.id == fileId } }
    }

    fun clearSelectedFiles() {
        _selectedFiles.value = emptyList()
    }

    fun updateSessionConfig(transform: (ShareSessionConfig) -> ShareSessionConfig) {
        _sessionConfig.update(transform)
    }

    // ==================== SENDER HOSTING ====================

    fun startSharingSession(onStarted: () -> Unit) {
        val files = _selectedFiles.value
        if (files.isEmpty()) {
            postSnackbar("Select at least one file or folder first.")
            return
        }
        if (_sessionConfig.value.passwordEnabled && _sessionConfig.value.password.length < 4) {
            postSnackbar("Password must be at least 4 characters.")
            return
        }

        viewModelScope.launch {
            _isStartingSession.value = true
            try {
                val prefs = preferences.value
                val effectiveConfig = _sessionConfig.value.copy(
                    signalingUrl = _sessionConfig.value.signalingUrl.ifBlank { prefs.signalingServerUrl }
                )
                transferEngine.startHostingSession(
                    files = files,
                    config = effectiveConfig,
                    senderDeviceName = prefs.deviceName
                )
                onStarted()
            } catch (e: Exception) {
                postSnackbar(e.message ?: "Failed to start encrypted P2P session.")
            } finally {
                _isStartingSession.value = false
            }
        }
    }

    fun respondToApproval(peerId: String, approved: Boolean) {
        transferEngine.respondToPeerApproval(peerId, approved)
    }

    fun stopSharingSession() {
        transferEngine.stopHostingSession()
        postSnackbar("Share session ended and keys wiped from memory.")
    }

    // ==================== RECEIVER FLOW ====================

    fun updateReceiveLinkInput(text: String) {
        _receiveUiState.update { it.copy(linkInput = text, errorMessage = null) }
    }

    fun updateReceivePasswordInput(text: String) {
        _receiveUiState.update { it.copy(passwordInput = text, errorMessage = null) }
    }

    fun inspectLink(
        rawLink: String = _receiveUiState.value.linkInput,
        onInvalidLink: (String) -> Unit = {}
    ) {
        _receiveUiState.update { it.copy(linkInput = rawLink, isConnecting = true, errorMessage = null) }
        when (val parsed = ShareLinkCodec.parse(rawLink)) {
            is ShareLinkParseResult.Invalid -> {
                _receiveUiState.update { it.copy(isConnecting = false, errorMessage = parsed.reason) }
                _invalidRouteReason.value = parsed.reason
                onInvalidLink(parsed.reason)
            }

            is ShareLinkParseResult.Valid -> {
                viewModelScope.launch {
                    val result = transferEngine.inspectShareLink(
                        parsedLink = parsed.link,
                        receiverDeviceName = preferences.value.deviceName
                    )
                    result.fold(
                        onSuccess = {
                            _receiveUiState.update { it.copy(isConnecting = false, errorMessage = null) }
                        },
                        onFailure = { err ->
                            _receiveUiState.update {
                                it.copy(
                                    isConnecting = false,
                                    errorMessage = err.message ?: "Could not connect to sender peer."
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    fun acceptIncomingTransfer(onAccepted: () -> Unit) {
        val inspected = inspectedSession.value ?: return
        val password = _receiveUiState.value.passwordInput
        if (inspected.passwordRequired && password.isBlank()) {
            _receiveUiState.update { it.copy(errorMessage = "Please enter the session password to decrypt.") }
            return
        }
        transferEngine.acceptAndDownload(
            password = password,
            receiverDeviceName = preferences.value.deviceName
        )
        _receiveUiState.update { it.copy(passwordInput = "", errorMessage = null) }
        onAccepted()
    }

    fun declineIncomingTransfer() {
        transferEngine.declineInspectedSession()
        _receiveUiState.update { it.copy(passwordInput = "", errorMessage = null) }
        postSnackbar("Transfer declined. No files were downloaded.")
    }

    fun retryLastReceive(onNavigateReceive: () -> Unit) {
        val lastLink = transferState.value.lastShareLink
        if (!lastLink.isNullOrBlank()) {
            _receiveUiState.update { it.copy(linkInput = lastLink, errorMessage = null) }
            inspectLink(lastLink)
            onNavigateReceive()
        }
    }

    // ==================== TRANSFER CONTROLS ====================

    fun pauseTransfer() = transferEngine.pauseTransfer()
    fun resumeTransfer() = transferEngine.resumeTransfer()
    fun cancelTransfer() = transferEngine.cancelTransfer()
    fun resetTransferState() = transferEngine.resetTransferState()

    // ==================== HISTORY ====================

    private suspend fun recordTransferHistory(input: TransferHistoryRecordInput) {
        historyRepo.insert(
            TransferHistoryEntity(
                roomId = input.roomId,
                direction = input.direction.name,
                fileSummary = input.fileSummary,
                fileCount = input.fileCount,
                totalBytes = input.totalBytes,
                peerDeviceName = input.peerDeviceName,
                connectionType = input.connectionType.name,
                status = input.status.name,
                sha256Preview = input.sha256Preview.take(16),
                timestampMs = input.timestampMs
            )
        )
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { historyRepo.deleteById(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepo.clearAll()
            postSnackbar("Local transfer history cleared.")
        }
    }

    // ==================== DEEP LINK & INCOMING SHARE INTENTS ====================

    fun handleIncomingIntent(
        intent: Intent?,
        onOpenReceive: () -> Unit,
        onOpenSend: () -> Unit,
        onOpenNotFound: () -> Unit
    ) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val url = intent.dataString ?: return
                inspectLink(
                    rawLink = url,
                    onInvalidLink = { onOpenNotFound() }
                )
                if (ShareLinkCodec.parse(url) is ShareLinkParseResult.Valid) {
                    onOpenReceive()
                }
            }

            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (uri != null) {
                    addSelectedUris(listOf(uri))
                    onOpenSend()
                }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                if (!uris.isNullOrEmpty()) {
                    addSelectedUris(uris)
                    onOpenSend()
                }
            }
        }
    }

    fun postSnackbar(msg: String) {
        _snackbarMessage.value = msg
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        transferEngine.stopHostingSession()
    }
}
