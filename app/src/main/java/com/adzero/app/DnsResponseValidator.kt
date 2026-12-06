package com.adzero.app

/** Validation result for an upstream DNS response. */
enum class DnsResponseStatus { VALID, TRUNCATED, INVALID }

/**
 * Validates the response envelope and exact question before a packet is
 * returned to the local VPN client. Resource-record parsing is intentionally
 * left to the platform resolver/client; this class never trusts response IDs
 * or question sections without checking them.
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

        val id = u16(response, 0)
        val flags = u16(response, 2)
        val questionCount = u16(response, 4)
        if (id != question.transactionId ||
            (flags and FLAG_QR) == 0 ||
            (flags and FLAG_OPCODE) != (question.requestFlags and FLAG_OPCODE) ||
            (flags and FLAG_RESERVED_Z) != 0 ||
            questionCount != 1
        ) return DnsResponseStatus.INVALID

        val questionEnd = HEADER_SIZE + question.questionBytes.size
        if (questionEnd > response.size) return DnsResponseStatus.INVALID
        if (!response.copyOfRange(HEADER_SIZE, questionEnd).contentEquals(question.questionBytes)) {
            return DnsResponseStatus.INVALID
        }

        return if ((flags and FLAG_TC) != 0) {
            DnsResponseStatus.TRUNCATED
        } else {
            DnsResponseStatus.VALID
        }
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 8) or
            (bytes[offset + 1].toInt() and 0xff)
}
