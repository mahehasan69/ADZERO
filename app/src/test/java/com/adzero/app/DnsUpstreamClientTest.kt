package com.adzero.app

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.concurrent.thread
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsUpstreamClientTest {
    private fun query(): ByteArray {
        val name = byteArrayOf(3, 97, 100, 115, 7, 101, 120, 97, 109, 112, 108, 101, 0)
        return ByteArray(12 + name.size + 4).also { packet ->
            packet[0] = 0x12
            packet[1] = 0x34
            packet[2] = 1
            packet[5] = 1
            name.copyInto(packet, 12)
            packet[12 + name.size + 1] = 1
            packet[12 + name.size + 3] = 1
        }
    }

    @Test fun forwardsOriginalQueryAndValidatesUpstreamReply() {
        DatagramSocket(0, InetAddress.getLoopbackAddress()).use { server ->
            val receivedQuery = ByteArray(65507)
            val serverThread = thread(isDaemon = true) {
                val incoming = DatagramPacket(receivedQuery, receivedQuery.size)
                server.receive(incoming)
                val request = incoming.data.copyOfRange(incoming.offset, incoming.offset + incoming.length)
                val response = request.copyOf().also {
                    it[2] = 0x81.toByte() // QR + RD
                    it[3] = 0x80.toByte() // RA
                }
                server.send(DatagramPacket(response, response.size, incoming.address, incoming.port))
            }

            val original = query()
            val question = DnsWire.parseQuery(original)!!
            var protectCalled = false
            val client = DnsUpstreamClient(
                InetSocketAddress(InetAddress.getLoopbackAddress(), server.localPort),
                1500
            ) {
                protectCalled = true
                true
            }

            val result = client.resolve(question)
            serverThread.join(2000)
            assertTrue(protectCalled)
            assertTrue(result is DnsUpstreamResult.Success)
            assertArrayEquals(original, receivedQuery.copyOfRange(0, original.size))
        }
    }

    @Test fun refusesToSendWhenVpnSocketProtectionFails() {
        DatagramSocket(0, InetAddress.getLoopbackAddress()).use { server ->
            val client = DnsUpstreamClient(
                InetSocketAddress(InetAddress.getLoopbackAddress(), server.localPort),
                100
            ) { false }
            val result = client.resolve(DnsWire.parseQuery(query())!!)
            assertEquals(
                DnsUpstreamResult.Failure(DnsUpstreamFailure.SOCKET_PROTECTION_DENIED),
                result
            )
        }
    }

    @Test fun reportsTimeoutInsteadOfSilentlyDroppingQuery() {
        DatagramSocket(0, InetAddress.getLoopbackAddress()).use { server ->
            val client = DnsUpstreamClient(
                InetSocketAddress(InetAddress.getLoopbackAddress(), server.localPort),
                100
            ) { true }
            val result = client.resolve(DnsWire.parseQuery(query())!!)
            assertEquals(DnsUpstreamResult.Failure(DnsUpstreamFailure.TIMEOUT), result)
        }
    }

    @Test fun rejectsMismatchedTransactionIdFromUpstream() {
        DatagramSocket(0, InetAddress.getLoopbackAddress()).use { server ->
            val serverThread = thread(isDaemon = true) {
                val incoming = DatagramPacket(ByteArray(512), 512)
                server.receive(incoming)
                val response = incoming.data.copyOfRange(incoming.offset, incoming.offset + incoming.length)
                response[0] = 0
                server.send(DatagramPacket(response, response.size, incoming.address, incoming.port))
            }
            val client = DnsUpstreamClient(
                InetSocketAddress(InetAddress.getLoopbackAddress(), server.localPort),
                1500
            ) { true }
            val result = client.resolve(DnsWire.parseQuery(query())!!)
            serverThread.join(2000)
            assertEquals(DnsUpstreamResult.Failure(DnsUpstreamFailure.INVALID_RESPONSE), result)
        }
    }
}
