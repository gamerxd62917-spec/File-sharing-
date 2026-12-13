package com.example

import com.example.crypto.CryptoEngine
import com.example.p2p.FileMetadataHelper
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class CryptoAndProtocolUnitTest {

    @Test
    fun `ecdh key agreement and aes-256-gcm roundtrip succeeds and rejects tampering`() {
        val roomId = CryptoEngine.generateRoomId()
        val fragmentSecret = CryptoEngine.generateMasterSecretBytes()

        val encodedSecret = CryptoEngine.encodeUrlSafeBase64(fragmentSecret)
        val decodedSecret = CryptoEngine.decodeUrlSafeBase64(encodedSecret)
        assertArrayEquals(fragmentSecret, decodedSecret)

        val senderKp = CryptoEngine.generateEcdhKeyPair()
        val receiverKp = CryptoEngine.generateEcdhKeyPair()

        val senderShared = CryptoEngine.deriveEcdhSharedSecret(senderKp, receiverKp.public.encoded)
        val receiverShared = CryptoEngine.deriveEcdhSharedSecret(receiverKp, senderKp.public.encoded)
        assertArrayEquals(senderShared, receiverShared)

        val senderAes = CryptoEngine.deriveSessionAesKey(senderShared, fragmentSecret, roomId)
        val receiverAes = CryptoEngine.deriveSessionAesKey(receiverShared, fragmentSecret, roomId)
        assertArrayEquals(senderAes, receiverAes)

        val aad = CryptoEngine.buildChunkAad(roomId, fileIndex = 0, chunkIndex = 42L)
        val plaintext = "SharePizza E2E encrypted chunk payload!".toByteArray(Charsets.UTF_8)
        val encrypted = CryptoEngine.encryptAesGcm(senderAes, plaintext, aad)
        val decrypted = CryptoEngine.decryptAesGcm(receiverAes, encrypted, aad)
        assertArrayEquals(plaintext, decrypted)

        // Tampering with AAD (reordered chunk) must fail GCM authentication
        var authFailed = false
        try {
            val wrongAad = CryptoEngine.buildChunkAad(roomId, fileIndex = 0, chunkIndex = 43L)
            CryptoEngine.decryptAesGcm(receiverAes, encrypted, wrongAad)
        } catch (_: AEADBadTagException) {
            authFailed = true
        }
        assertTrue("Expected AEADBadTagException for tampered AAD", authFailed)
    }

    @Test
    fun `password proof verifies matching passphrase and rejects mismatch`() {
        val roomId = "PZ-ABCD-EFGH"
        val salt = CryptoEngine.generateSalt(16)
        val proofA = CryptoEngine.derivePasswordProof("secret-slice-99", salt, roomId)
        val proofB = CryptoEngine.derivePasswordProof("secret-slice-99", salt, roomId)
        val proofWrong = CryptoEngine.derivePasswordProof("wrong-password", salt, roomId)

        assertTrue(CryptoEngine.constantTimeEquals(proofA, proofB))
        assertFalse(CryptoEngine.constantTimeEquals(proofA, proofWrong))
    }

    @Test
    fun `filename sanitizer blocks directory traversal`() {
        val sanitized = FileMetadataHelper.sanitizeFilename("../../etc/passwd")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertEquals("passwd", sanitized)
    }
}
