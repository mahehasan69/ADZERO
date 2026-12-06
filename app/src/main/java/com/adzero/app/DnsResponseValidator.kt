package com.adzero.app

import java.nio.charset.StandardCharsets

/** Validation result for an upstream DNS response. */
enum class DnsResponseStatus { VALID, TRUNCATED, INVALID }

/**
 * Checks the upstream response ID, flags, question count and echoed question.
 * Resource records are intentionally opaque; this validator does not rewrite
 * or manufacture upstream answer data.
 */
object DnsResponseValidator {
    private const val HEADER_SIZE = 12
    private const val FLAG_QR = 0x8000
    private const val FLAG_OPCODE = 0x7800
    private const val FLAG_TC = 0x0200
    private const val FLAG_RESERVED_Z = 0x0040
    private const val MAX_UDP_PAYLOAD = 65507

    fun validate(question: DnsQuestion, response: ByteArray): DnsResponseStatus {
        if (response.size < HEADER_SIZE || response.size > MAX_UDP_PAYLOAD) {
            return DnsResponseStatus.INVALID
        }

        val flags = u16(response, 2)
        if (u16(response, 0) != question.transactionId ||
            (flags and FLAG_QR) == 0 ||
            (flags and FLAG_OPCODE) != (question.requestFlags and FLAG_OPCODE) ||
            (flags and FLAG_RESERVED_Z) != 0 ||
            u16(response, 4) != 1
        ) return DnsResponseStatus.INVALID

        val echoed = readQuestion(response) ?: return DnsResponseStatus.INVALID
        if (!echoed.hostname.equals(question.hostname, ignoreCase = true) ||
            echoed.type != question.recordType ||
            echoed.recordClass != question.recordClass
        ) return DnsResponseStatus.INVALID

        return if ((flags and FLAG_TC) != 0) {
            DnsResponseStatus.TRUNCATED
        } else {
            DnsResponseStatus.VALID
        }
    }

    private data class EchoedQuestion(
        val hostname: String,
        val type: Int,
        val recordClass: Int
    )

    /** Parses an uncompressed question name with strict bounds checking. */
    private fun readQuestion(message: ByteArray): EchoedQuestion? {
        var offset = HEADER_SIZE
        var wireLength = 1
        val labels = ArrayList<String>()

        while (true) {
            if (offset >= message.size) return null
            val length = message[offset++].toInt() and 0xff
            if (length == 0) break
            if (length > 63 || (length and 0xc0) != 0 || offset + length > message.size) {
                return null
            }
            wireLength += length + 1
            if (wireLength > 255) return null
            val labelBytes = message.copyOfRange(offset, offset + length)
            if (labelBytes.any { (it.toInt() and 0xff) !in 0x21..0x7e }) return null
            labels.add(String(labelBytes, StandardCharsets.US_ASCII))
            offset += length
        }

        if (labels.isEmpty() || offset + 4 > message.size) return null
        return EchoedQuestion(
            hostname = labels.joinToString("."),
            type = u16(message, offset),
            recordClass = u16(message, offset + 2)
        )
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 8) or
            (bytes[offset + 1].toInt() and 0xff)
}
