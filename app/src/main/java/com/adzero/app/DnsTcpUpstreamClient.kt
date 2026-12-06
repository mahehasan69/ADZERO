package com.adzero.app

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * DNS-over-TCP fallback for UDP truncation or UDP transport failures.
 * The socket must be protected before connect so it bypasses the local VPN.
 */
class DnsTcpUpstreamClient(
    private val resolver: InetSocketAddress,
    private val timeoutMillis: Int,
    private val protectSocket: (Socket) -> Boolean
) {
    fun resolve(question: DnsQuestion): DnsUpstreamResult {
        if (resolver.isUnresolved || resolver.port !in 1..65535) {
            return DnsUpstreamResult.Failure(DnsUpstreamFailure.INVALID_CONFIGURATION)
        }
        val request = question.queryBytes
        if (request.size !in 12..65535) {
            return DnsUpstreamResult.Failure(DnsUpstreamFailure.INVALID_CONFIGURATION)
        }
        return try {
            Socket().use { socket ->
                if (!protectSocket(socket)) {
                    return DnsUpstreamResult.Failure(DnsUpstreamFailure.SOCKET_PROTECTION_DENIED)
                }
                socket.connect(resolver, timeoutMillis)
                socket.soTimeout = timeoutMillis
                val output = DataOutputStream(socket.getOutputStream())
                output.writeShort(request.size)
                output.write(request)
                output.flush()

                val input = DataInputStream(socket.getInputStream())
                val responseLength = input.readUnsignedShort()
                if (responseLength < 12) {
                    return DnsUpstreamResult.Failure(DnsUpstreamFailure.INVALID_RESPONSE)
                }
                val response = ByteArray(responseLength)
                input.readFully(response)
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
