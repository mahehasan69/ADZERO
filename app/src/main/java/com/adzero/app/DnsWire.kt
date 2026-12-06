package com.adzero.app

import java.nio.charset.StandardCharsets

/**
 * Minimal, strict DNS-over-UDP wire codec for standard single-question queries.
 *
 * This component does not open sockets or route packets. It parses a DNS
 * message and can create a standards-shaped NXDOMAIN response for a blocked
 * question. Transport, EDNS handling and upstream forwarding are separate
 * milestones.
 */
data class DnsQuestion(
    val transactionId: Int,
    val requestFlags: Int,
    val hostname: String,
    val recordType: Int,
    val recordClass: Int,
    internal val questionBytes: ByteArray
)

object DnsWire {
    private const val HEADER_SIZE = 12
    private const val MAX_UDP_DNS_MESSAGE = 65535
    private const val FLAG_QR = 0x8000
    private const val FLAG_OPCODE = 0x7800
    private const val FLAG_TC = 0x0200
    private const val FLAG_RD = 0x0100
    private const val FLAG_CD = 0x0010
    private const val FLAG_RA = 0x0080

    /** Returns null for malformed, unsupported or non-query DNS messages. */
    fun parseQuery(message: ByteArray): DnsQuestion? {
        if (message.size < HEADER_SIZE || message.size > MAX_UDP_DNS_MESSAGE) return null

        val id = u16(message, 0)
        val flags = u16(message, 2)
        val questionCount = u16(message, 4)
        val answerCount = u16(message, 6)
        val authorityCount = u16(message, 8)
        val additionalCount = u16(message, 10)

        if ((flags and FLAG_QR) != 0 || (flags and FLAG_OPCODE) != 0 ||
            (flags and FLAG_TC) != 0 || questionCount != 1 ||
            answerCount != 0 || authorityCount != 0
        ) return null

        // Additional records are intentionally rejected until EDNS is implemented.
        if (additionalCount != 0) return null

        var offset = HEADER_SIZE
        val labels = ArrayList<String>()
        var wireNameLength = 1

        while (true) {
            if (offset >= message.size) return null
            val length = message[offset].toInt() and 0xff
            offset++

            if (length == 0) break
            // Compression pointers and reserved label encodings are not accepted in queries.
            if (length > 63 || (length and 0xc0) != 0) return null
            if (offset + length > message.size) return null

            wireNameLength += length + 1
            if (wireNameLength > 255) return null

            val labelBytes = message.copyOfRange(offset, offset + length)
            if (labelBytes.any { (it.toInt() and 0xff) !in 0x21..0x7e }) return null
            val label = String(labelBytes, StandardCharsets.US_ASCII)
            if (label.contains('.')) return null
            labels.add(label)
            offset += length
        }

        if (labels.isEmpty() || offset + 4 != message.size) return null
        val qtype = u16(message, offset)
        val qclass = u16(message, offset + 2)
        if (qtype == 0 || qclass != 1) return null

        val hostname = labels.joinToString(".").lowercase()
        val question = message.copyOfRange(HEADER_SIZE, message.size)
        return DnsQuestion(id, flags, hostname, qtype, qclass, question)
    }

    /**
     * Creates a negative response retaining the request ID and original question.
     * RCODE=3 (NXDOMAIN); no answer records are fabricated.
     */
    fun blockedNxDomain(question: DnsQuestion): ByteArray {
        val response = ByteArray(HEADER_SIZE + question.questionBytes.size)
        put16(response, 0, question.transactionId)
        val flags = FLAG_QR or FLAG_RA or
            (question.requestFlags and (FLAG_RD or FLAG_CD)) or 3
        put16(response, 2, flags)
        put16(response, 4, 1)
        put16(response, 6, 0)
        put16(response, 8, 0)
        put16(response, 10, 0)
        question.questionBytes.copyInto(response, HEADER_SIZE)
        return response
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xff) shl 8) or
            (bytes[offset + 1].toInt() and 0xff)

    private fun put16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = ((value ushr 8) and 0xff).toByte()
        bytes[offset + 1] = (value and 0xff).toByte()
    }
}
