package com.example.p2p

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Zero-knowledge WSS Signaling Client for global WebRTC/P2P room discovery.
 * Coordinates Room IDs and ephemeral public peer endpoints ONLY — never transmits
 * the URL `#fragment` encryption secret or unencrypted file contents.
 */
class SignalingClient {

    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun connect(
        wssUrl: String,
        roomId: String,
        role: String,
        publicEndpoint: String?,
        onSignalMessage: (JSONObject) -> Unit = {}
    ) {
        disconnect()
        if (!wssUrl.startsWith("wss://", ignoreCase = true)) {
            _lastError.value = "Signaling URL must use encrypted WSS (wss://)."
            return
        }

        val request = Request.Builder().url(wssUrl).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _isConnected.value = true
                _lastError.value = null
                val joinMsg = JSONObject().apply {
                    put("type", "join")
                    put("roomId", roomId)
                    put("role", role)
                    if (!publicEndpoint.isNullOrBlank()) {
                        put("candidate", publicEndpoint)
                    }
                }
                webSocket.send(joinMsg.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    onSignalMessage(json)
                } catch (_: Exception) {
                    // Ignore malformed signaling frame
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _isConnected.value = false
                _lastError.value = t.message ?: "Signaling connection unavailable"
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _isConnected.value = false
            }
        })
    }

    fun sendJson(payload: JSONObject) {
        webSocket?.send(payload.toString())
    }

    fun disconnect() {
        try {
            webSocket?.close(1000, "Session ended")
        } catch (_: Exception) {
        }
        webSocket = null
        _isConnected.value = false
    }
}
