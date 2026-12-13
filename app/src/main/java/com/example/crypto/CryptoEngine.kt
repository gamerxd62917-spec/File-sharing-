package com.example.crypto

import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic engine providing real end-to-end encryption for SharePizza:
 * - ECDH P-256 (secp256r1) ephemeral key agreement
 * - HKDF-SHA256 session key derivation combining ECDH secret + out-of-band URL fragment key
 * - PBKDF2-HMAC-SHA256 (100k iterations) password proof verification
 * - AES-256-GCM authenticated chunk encryption with unique 96-bit nonces and AAD
 * - Streaming SHA-256 integrity hashing
 */
object CryptoEngine {

    private const val AES_KEY_SIZE_BYTES = 32 // 256-bit
    private const val GCM_NONCE_BYTES = 12 // 96-bit
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 100_000
    private const val ROOM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private val secureRandom = SecureRandom()

    fun generateRoomId(): String {
        val part1 = buildString(4) {
            repeat(4) { append(ROOM_ALPHABET[secureRandom.nextInt(ROOM_ALPHABET.length)]) }
        }
        val part2 = buildString(4) {
            repeat(4) { append(ROOM_ALPHABET[secureRandom.nextInt(ROOM_ALPHABET.length)]) }
        }
        return "PZ-$part1-$part2"
    }

    fun generateMasterSecretBytes(): ByteArray = ByteArray(AES_KEY_SIZE_BYTES).also {
        secureRandom.nextBytes(it)
    }

    fun generateSalt(length: Int = 16): ByteArray = ByteArray(length).also {
        secureRandom.nextBytes(it)
    }

    fun generateEcdhKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    fun deriveEcdhSharedSecret(localKeyPair: KeyPair, remotePublicKeyEncoded: ByteArray): ByteArray {
        val keyFactory = KeyFactory.getInstance("EC")
        val remotePubKey = keyFactory.generatePublic(X509EncodedKeySpec(remotePublicKeyEncoded))
        val keyAgreement = KeyAgreement.getInstance("ECDH")
        keyAgreement.init(localKeyPair.private)
        keyAgreement.doPhase(remotePubKey, true)
        return keyAgreement.generateSecret()
    }

    /**
     * Derives a 256-bit AES session key using HKDF-SHA256 from both the ECDH shared secret
     * and the out-of-band fragment key (so neither a MITM signaling server nor an eavesdropper
     * without the URL fragment can derive the transport key).
     */
    fun deriveSessionAesKey(
        ecdhSharedSecret: ByteArray,
        fragmentSecret: ByteArray,
        roomId: String
    ): ByteArray {
        val ikm = ByteArray(ecdhSharedSecret.size + fragmentSecret.size)
        System.arraycopy(ecdhSharedSecret, 0, ikm, 0, ecdhSharedSecret.size)
        System.arraycopy(fragmentSecret, 0, ikm, ecdhSharedSecret.size, fragmentSecret.size)

        val salt = sha256("SharePizza-Salt-$roomId".toByteArray(Charsets.UTF_8))
        val prk = hmacSha256(salt, ikm)
        val info = "SharePizza-AES256GCM-v1|$roomId".toByteArray(Charsets.UTF_8)

        val t1Input = ByteArray(info.size + 1)
        System.arraycopy(info, 0, t1Input, 0, info.size)
        t1Input[info.size] = 0x01
        return hmacSha256(prk, t1Input).copyOf(AES_KEY_SIZE_BYTES)
    }

    /**
     * Derives a verifier proof for password-protected sessions using PBKDF2-HMAC-SHA256
     * bound to the session salt and room ID. Plaintext passwords never cross the wire.
     */
    fun derivePasswordProof(password: String, salt: ByteArray, roomId: String): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = skf.generateSecret(spec).encoded
        spec.clearPassword()
        return hmacSha256(derived, "SharePizza-PassProof|$roomId".toByteArray(Charsets.UTF_8))
    }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    /**
     * Encrypts plaintext bytes using AES-256-GCM with a fresh cryptographically random
     * 96-bit nonce and Associated Authenticated Data (AAD).
     * Returns [12-byte nonce || ciphertext + 16-byte GCM tag].
     */
    fun encryptAesGcm(keyBytes: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray {
        val nonce = ByteArray(GCM_NONCE_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(keyBytes, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        val cipherText = cipher.doFinal(plaintext)

        return ByteBuffer.allocate(nonce.size + cipherText.size)
            .put(nonce)
            .put(cipherText)
            .array()
    }

    /**
     * Decrypts [12-byte nonce || ciphertext + 16-byte GCM tag] using AES-256-GCM
     * and authenticates the AAD. Throws AEADBadTagException on any tampering or wrong key.
     */
    fun decryptAesGcm(keyBytes: ByteArray, packed: ByteArray, aad: ByteArray): ByteArray {
        require(packed.size > GCM_NONCE_BYTES + 16) { "Encrypted payload too short" }
        val nonce = packed.copyOfRange(0, GCM_NONCE_BYTES)
        val cipherText = packed.copyOfRange(GCM_NONCE_BYTES, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(keyBytes, "AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return cipher.doFinal(cipherText)
    }

    fun buildChunkAad(roomId: String, fileIndex: Int, chunkIndex: Long): ByteArray {
        return "$roomId|$fileIndex|$chunkIndex".toByteArray(Charsets.UTF_8)
    }

    fun newSha256Digest(): MessageDigest = MessageDigest.getInstance("SHA-256")

    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private const val B64_URL_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun encodeUrlSafeBase64(bytes: ByteArray): String {
        val out = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i++].toInt() and 0xFF
            val hasB1 = i < bytes.size
            val b1 = if (hasB1) bytes[i++].toInt() and 0xFF else 0
            val hasB2 = i < bytes.size
            val b2 = if (hasB2) bytes[i++].toInt() and 0xFF else 0

            out.append(B64_URL_CHARS[b0 ushr 2])
            out.append(B64_URL_CHARS[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (hasB1) out.append(B64_URL_CHARS[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            if (hasB2) out.append(B64_URL_CHARS[b2 and 0x3F])
        }
        return out.toString()
    }

    fun decodeUrlSafeBase64(text: String): ByteArray {
        val cleaned = text.trim().trimEnd('=')
        val out = ByteArray((cleaned.length * 3) / 4)
        var outIdx = 0
        var buffer = 0
        var bits = 0
        for (ch in cleaned) {
            val v = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '-', '+' -> 62
                '_', '/' -> 63
                else -> throw IllegalArgumentException("Invalid Base64 character: $ch")
            }
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[outIdx++] = ((buffer ushr bits) and 0xFF).toByte()
            }
        }
        return if (outIdx == out.size) out else out.copyOf(outIdx)
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }
}
