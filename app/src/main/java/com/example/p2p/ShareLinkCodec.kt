package com.example.p2p

import android.net.Uri
import com.example.crypto.CryptoEngine
import java.net.URLDecoder
import java.net.URLEncoder

data class ParsedShareLink(
    val roomId: String,
    val fragmentKeyBytes: ByteArray,
    val directHost: String?,
    val directPort: Int?,
    val signalingUrl: String?,
    val rawUrl: String
)

sealed class ShareLinkParseResult {
    data class Valid(val link: ParsedShareLink) : ShareLinkParseResult()
    data class Invalid(val reason: String) : ShareLinkParseResult()
}

/**
 * Encodes and parses SharePizza links while strictly preserving zero-knowledge privacy:
 * The 256-bit encryption secret `k` is placed ONLY in the URI `#fragment` (which browsers
 * and HTTP clients never transmit to web servers or log in access logs).
 */
object ShareLinkCodec {

    private val ROOM_REGEX = Regex("^PZ-[A-Z2-9]{4}-[A-Z2-9]{4}$")

    fun buildShareUrl(
        roomId: String,
        fragmentKeyBytes: ByteArray,
        directHost: String?,
        directPort: Int?,
        signalingUrl: String?
    ): String {
        val keyB64 = CryptoEngine.encodeUrlSafeBase64(fragmentKeyBytes)
        val fragmentParts = mutableListOf("k=$keyB64")
        if (!directHost.isNullOrBlank() && directPort != null && directPort in 1..65535) {
            fragmentParts += "h=${URLEncoder.encode(directHost, "UTF-8")}"
            fragmentParts += "p=$directPort"
        }
        if (!signalingUrl.isNullOrBlank()) {
            fragmentParts += "s=${URLEncoder.encode(signalingUrl, "UTF-8")}"
        }
        return "https://sharepizza.app/s/$roomId#${fragmentParts.joinToString("&")}"
    }

    fun parse(input: String): ShareLinkParseResult {
        val trimmed = input.trim()
        if (trimmed.isBlank()) {
            return ShareLinkParseResult.Invalid("Empty share link or code.")
        }

        val normalized = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("sharepizza://", ignoreCase = true) -> trimmed
            else -> return ShareLinkParseResult.Invalid("Unsupported link format. Expected a SharePizza link (https://sharepizza.app/s/... or sharepizza://s/...).")
        }

        val uri = try {
            Uri.parse(normalized)
        } catch (_: Exception) {
            return ShareLinkParseResult.Invalid("Malformed SharePizza URI.")
        }

        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        val pathSegments = uri.pathSegments

        val roomId = when {
            scheme == "sharepizza" && host == "s" && pathSegments.isNotEmpty() -> pathSegments.first()
            scheme == "https" && (host == "sharepizza.app" || host == "sharepizza.example") &&
                pathSegments.size >= 2 && pathSegments[0] == "s" -> pathSegments[1]
            else -> return ShareLinkParseResult.Invalid("Link does not match a valid SharePizza session route.")
        }.uppercase()

        if (!ROOM_REGEX.matches(roomId)) {
            return ShareLinkParseResult.Invalid("Invalid Room ID format ($roomId).")
        }

        val fragment = uri.encodedFragment
        if (fragment.isNullOrBlank()) {
            return ShareLinkParseResult.Invalid("Missing end-to-end encryption key fragment (#k=...).")
        }

        val params = mutableMapOf<String, String>()
        fragment.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0 && idx < pair.length - 1) {
                val k = pair.substring(0, idx)
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                params[k] = v
            }
        }

        val keyB64 = params["k"]
            ?: return ShareLinkParseResult.Invalid("Encryption secret missing from link fragment.")

        val keyBytes = try {
            CryptoEngine.decodeUrlSafeBase64(keyB64)
        } catch (_: Exception) {
            return ShareLinkParseResult.Invalid("Corrupted encryption key in link fragment.")
        }

        if (keyBytes.size != 32) {
            return ShareLinkParseResult.Invalid("Invalid AES-256 key length (${keyBytes.size * 8} bits).")
        }

        val directHost = params["h"]?.takeIf { isValidHostCandidate(it) }
        val directPort = params["p"]?.toIntOrNull()?.takeIf { it in 1..65535 }
        val signalingUrl = params["s"]?.takeIf {
            it.startsWith("wss://", ignoreCase = true)
        }

        return ShareLinkParseResult.Valid(
            ParsedShareLink(
                roomId = roomId,
                fragmentKeyBytes = keyBytes,
                directHost = directHost,
                directPort = directPort,
                signalingUrl = signalingUrl,
                rawUrl = normalized
            )
        )
    }

    private fun isValidHostCandidate(host: String): Boolean {
        if (host.length > 64) return false
        return host.all { it.isLetterOrDigit() || it == '.' || it == ':' || it == '-' }
    }
}
