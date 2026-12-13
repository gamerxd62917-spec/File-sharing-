package com.example.p2p

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.nio.ByteBuffer
import java.security.SecureRandom

data class NetworkProbeResult(
    val localIpv4: String,
    val publicEndpoint: String?,
    val stunReachable: Boolean
)

/**
 * Performs real local network interface discovery and RFC 5389 STUN Binding Request
 * against Google's public STUN servers to discover the device's reflexive public IP:port.
 */
object StunClient {

    private const val STUN_MAGIC_COOKIE = 0x2112A442
    private val STUN_SERVERS = listOf(
        "stun.l.google.com" to 19302,
        "stun1.l.google.com" to 19302
    )

    suspend fun probeNetwork(): NetworkProbeResult = withContext(Dispatchers.IO) {
        val localIp = findLocalIpv4Address() ?: "127.0.0.1"
        val publicEndpoint = queryStunReflexiveAddress()
        NetworkProbeResult(
            localIpv4 = localIp,
            publicEndpoint = publicEndpoint,
            stunReachable = publicEndpoint != null
        )
    }

    fun findLocalIpv4Address(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            var fallback: String? = null
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                val addrs = ni.inetAddresses
                for (addr in addrs) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ni.name.startsWith("wlan") || ni.name.startsWith("eth") || ni.name.startsWith("ap")) {
                            return ip
                        }
                        if (fallback == null) fallback = ip
                    }
                }
            }
            fallback
        } catch (_: Exception) {
            null
        }
    }

    private fun queryStunReflexiveAddress(): String? {
        val random = SecureRandom()
        for ((host, port) in STUN_SERVERS) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket().apply { soTimeout = 1800 }
                val transactionId = ByteArray(12).also { random.nextBytes(it) }
                val req = ByteBuffer.allocate(20).apply {
                    putShort(0x0001) // Binding Request
                    putShort(0x0000) // Message length = 0
                    putInt(STUN_MAGIC_COOKIE)
                    put(transactionId)
                }.array()

                val address = InetAddress.getByName(host)
                socket.send(DatagramPacket(req, req.size, address, port))

                val respBuf = ByteArray(512)
                val respPacket = DatagramPacket(respBuf, respBuf.size)
                socket.receive(respPacket)

                val parsed = parseXorMappedAddress(respBuf, respPacket.length)
                if (parsed != null) return parsed
            } catch (_: Exception) {
                // Try next STUN server
            } finally {
                socket?.close()
            }
        }
        return null
    }

    private fun parseXorMappedAddress(data: ByteArray, length: Int): String? {
        if (length < 20) return null
        val buf = ByteBuffer.wrap(data, 0, length)
        val msgType = buf.short.toInt() and 0xFFFF
        if (msgType != 0x0101) return null // Binding Success Response
        val msgLength = buf.short.toInt() and 0xFFFF
        val magicCookie = buf.int
        if (magicCookie != STUN_MAGIC_COOKIE) return null
        buf.position(20) // skip 12-byte transaction ID

        val end = minOf(length, 20 + msgLength)
        while (buf.position() + 4 <= end) {
            val attrType = buf.short.toInt() and 0xFFFF
            val attrLen = buf.short.toInt() and 0xFFFF
            if (buf.position() + attrLen > end) break

            if (attrType == 0x0020 && attrLen >= 8) { // XOR-MAPPED-ADDRESS
                buf.get() // reserved
                val family = buf.get().toInt() and 0xFF
                if (family == 0x01) { // IPv4
                    val xPort = (buf.short.toInt() and 0xFFFF) xor (STUN_MAGIC_COOKIE ushr 16)
                    val xAddr = buf.int xor STUN_MAGIC_COOKIE
                    val ip = "${(xAddr ushr 24) and 0xFF}.${(xAddr ushr 16) and 0xFF}.${(xAddr ushr 8) and 0xFF}.${xAddr and 0xFF}"
                    return "$ip:$xPort"
                }
            } else {
                val padded = (attrLen + 3) and 3.inv()
                val nextPos = buf.position() + padded
                if (nextPos > end) break
                buf.position(nextPos)
            }
        }
        return null
    }
}
