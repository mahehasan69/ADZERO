package com.adzero.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Ipv4UdpPacketTest {
    private val dnsIp = byteArrayOf(10, 111, 0, 1)
    private val clientIp = byteArrayOf(10, 111, 0, 2)

    private fun requestPacket(): ByteArray {
        val dns = byteArrayOf(1, 2, 3, 4)
        val packet = ByteArray(20 + 8 + dns.size)
        packet[0] = 0x45
        packet[2] = 0
        packet[3] = packet.size.toByte()
        packet[8] = 64
        packet[9] = 17
        clientIp.copyInto(packet, 12)
        dnsIp.copyInto(packet, 16)
        packet[20] = 0x30
        packet[21] = 0x39
        packet[22] = 0
        packet[23] = 53
        packet[24] = 0
        packet[25] = (8 + dns.size).toByte()
        dns.copyInto(packet, 28)
        return packet
    }

    @Test fun parsesDnsUdpPacket() {
        val request = requireNotNull(Ipv4UdpPacket.parse(requestPacket(), dnsIp))
        assertArrayEquals(clientIp, request.sourceAddress)
        assertEquals(12345, request.sourcePort)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), request.payload)
    }

    @Test fun rejectsWrongDestinationAndMalformedLength() {
        assertNull(Ipv4UdpPacket.parse(requestPacket(), byteArrayOf(10, 111, 0, 9)))
        val malformed = requestPacket().also { it[25] = 1 }
        assertNull(Ipv4UdpPacket.parse(malformed, dnsIp))
    }

    @Test fun buildsReplyBackToOriginalClient() {
        val request = requireNotNull(Ipv4UdpPacket.parse(requestPacket(), dnsIp))
        val dns = byteArrayOf(9, 8, 7)
        val response = requireNotNull(Ipv4UdpPacket.response(request, dns, dnsIp))
        assertArrayEquals(dnsIp, response.copyOfRange(12, 16))
        assertArrayEquals(clientIp, response.copyOfRange(16, 20))
        assertEquals(53, ((response[20].toInt() and 0xff) shl 8) or (response[21].toInt() and 0xff))
        assertEquals(12345, ((response[22].toInt() and 0xff) shl 8) or (response[23].toInt() and 0xff))
        assertArrayEquals(dns, response.copyOfRange(28, response.size))
    }
}