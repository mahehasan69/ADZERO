package com.adzero.app

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException

enum class DnsUpstreamFailure {
    INVALID_CONFIGURATION,
    SOCKET_PROTECTION_DENIED,
    TIMEOUT,
    INVALID_RESPONSE,
    TRUNCATED_RESPONSE,
    IO_ERROR
}

sealed interface DnsUpstreamResult {
    data class Success(val packet: ByteArray) : DnsUpstreamResult
    data class Failure(val reason: DnsUpstreamFailure) : DnsUpstreamResult
}

/**
 * One-shot UDP DNS transport. The socket-protection callback is mandatory:
 * Android VPN integration must pass VpnService.protect(socket) so this
 * upstream request cannot be routed back into ADZERO's own TUN interface.
 *
 * The resolver is explicitly supplied by the caller; no provider or remote
 * endpoint is silently selected by this class.
 */
class DnsUpstreamClient(
    private val resolver: InetSocketAddress,
    private val timeoutMillis: Int,
    private val protectSocket: (DatagramSocket) -> Boolean
) {
    init {
        require(timeoutMillis in 1..30_000) { "DNS timeout must be between 1 and 30000 ms" }
    }

    fun resolve(question: DnsQuestion): DnsUpstreamResult {
        if (resolver.isUnresolved || resolver.port !in 1..65535) {
            return DnsUpstreamResult.Failure(DnsUpstreamFailure.INVALID_CONFIGURATION)
        }
        val request = question.queryBytes
        if (request.size !in 12..65507) {
            return DnsUpstreamResult.Failure(DnsUpstreamFailure.INVALID_CONFIGURATION)
        }

        return try {
            DatagramSocket().use { socket ->
                // Protect before connect/send, while the socket is still unbound.
                val protected = try {
                    protectSocket(socket)
                } catch (_: Exception) {
                    false
                }
                if (!protected) {
                    return DnsUpstreamResult.Failure(DnsUpstreamFailure.SOCKET_PROTECTION_DENIED)
                }

                socket.soTimeout = timeoutMillis
                socket.connect(resolver)
                socket.send(DatagramPacket(request, request.size, resolver))

                val receiveBuffer = ByteArray(65507)
                val incoming = DatagramPacket(receiveBuffer, receiveBuffer.size)
                socket.receive(incoming)

                if (incoming.address != resolver.address || incoming.port != resolver.port) {
                    return DnsUpstreamResult.Failure(DnsUpstreamFailure.INVALID_RESPONSE)
                }

                val response = incoming.data.copyOfRange(incoming.offset, incoming.offset + incoming.length)
                when (DnsResponseValidator.validate(question, response)) {
                    DnsResponseStatus.VALID -> DnsUpstreamResult.Success(response)
                    DnsResponseStatus.TRUNCATED -> DnsUpstreamResult.Failure(DnsUpstreamFailure.TRUNCATED_RESPONSE)
                    DnsResponseStatus.INVALID -> DnsUpstreamResult.Failure(DnsUpstreamFailure.INVALID_RESPONSE)
                }
            }
        } catch (_: SocketTimeoutException) {
            DnsUpstreamResult.Failure(DnsUpstreamFailure.TIMEOUT)
        } catch (_: IOException) {
            DnsUpstreamResult.Failure(DnsUpstreamFailure.IO_ERROR)
        } catch (_: SecurityException) {
            DnsUpstreamResult.Failure(DnsUpstreamFailure.IO_ERROR)
        }
    }
}
