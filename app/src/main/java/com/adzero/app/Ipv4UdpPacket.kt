package com.adzero.app

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class Ipv4UdpRequest(
    val sourceAddress: ByteArray,
    val sourcePort: Int,
    val destinationAddress: ByteArray,
    val payload: ByteArray
)

/** Strict IPv4/UDP codec for DNS packets addressed to ADZERO's synthetic DNS IP. */
object Ipv4UdpPacket {
    fun parse(packet: ByteArray, expectedDestination: ByteArray): Ipv4UdpRequest? {
        if (packet.size < 28 || expectedDestination.size != 4) return null
        if ((packet[0].toInt() ushr 4 and 0x0f) != 4) return null
        val ihl = (packet[0].toInt() and 0x0f) * 4
        if (ihl < 20 || packet.size < ihl + 8) return null
        val totalLength = u16(packet, 2)
        if (totalLength != packet.size || totalLength < ihl + 8) return null
        if (packet[9].toInt() and 0xff != 17) return null
        val fragment = u16(packet, 6)
        if ((fragment and 0x3fff) != 0) return null
        val destination = packet.copyOfRange(16, 20)
        if (!destination.contentEquals(expectedDestination)) return null
        val udpLength = u16(packet, ihl + 4)
        if (udpLength < 8 || ihl + udpLength != totalLength) return null
        val destinationPort = u16(packet, ihl + 2)
        if (destinationPort != 53) return null
        return Ipv4UdpRequest(
            sourceAddress = packet.copyOfRange(12, 16),
            sourcePort = u16(packet, ihl),
            destinationAddress = destination,
            payload = packet.copyOfRange(ihl + 8, totalLength)
        )
    }

    fun response(request: Ipv4UdpRequest, dnsResponse: ByteArray, dnsServerAddress: ByteArray): ByteArray? {
        if (dnsServerAddress.size != 4 || dnsResponse.size > 4096 || request.sourceAddress.size != 4) return null
        val udpLength = 8 + dnsResponse.size
        val totalLength = 20 + udpLength
        if (totalLength > 65535) return null
        val out = ByteArray(totalLength)
        out[0] = 0x45
        put16(out, 2, totalLength)
        out[8] = 64
        out[9] = 17
        dnsServerAddress.copyInto(out, 12)
        request.sourceAddress.copyInto(out, 16)
        put16(out, 10, checksum(out, 0, 20))
        put16(out, 20, 53)
        put16(out, 22, request.sourcePort)
        put16(out, 24, udpLength)
        dnsResponse.copyInto(out, 28)
        put16(out, 26, udpChecksum(out, 12, 16, 20, udpLength))
        return out
    }

    private fun udpChecksum(packet: ByteArray, sourceOffset: Int, destOffset: Int, udpOffset: Int, udpLength: Int): Int {
        var sum = 0L
        for (i in 0 until 4 step 2) {
            sum += u16(packet, sourceOffset + i)
            sum += u16(packet, destOffset + i)
        }
        sum += 17
        sum += udpLength
        var i = udpOffset
        while (i + 1 < udpOffset + udpLength) {
            sum += u16(packet, i)
            i += 2
        }
        if (i < udpOffset + udpLength) sum += (packet[i].toInt() and 0xff) shl 8
        while ((sum ushr 16) != 0L) sum = (sum and 0xffff) + (sum ushr 16)
        val result = sum.inv().toInt() and 0xffff
        return if (result == 0) 0xffff else result
    }

    private fun checksum(bytes: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i + 1 < offset + length) {
            sum += u16(bytes, i)
            i += 2
        }
        while ((sum ushr 16) != 0L) sum = (sum and 0xffff) + (sum ushr 16)
        return sum.inv().toInt() and 0xffff
    }

    private fun u16(bytes: ByteArray, offset: Int) =
        ((bytes[offset].toInt() and 0xff) shl 8) or (bytes[offset + 1].toInt() and 0xff)

    private fun put16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr 8).toByte()
        bytes[offset + 1] = value.toByte()
    }
}
