package com.adzero.app

import java.nio.charset.StandardCharsets

/**
 * Minimal, strict DNS-over-UDP wire codec for standard single-question queries.
 *
 * This component does not open sockets or route packets. It parses a DNS
 * message and can create a standards-shaped NXDOMAIN response for a blocked
 * question. A single EDNS(0) OPT record is validated and ignored. Transport
 * and upstream forwarding are separate milestones.
 */
data class DnsQuestion(
    val transactionId: Int,
    val requestFlags: Int,
    val hostname: String,
    val recordType: Int,
    val recordClass: Int,
    internal val questionBytes: ByteArray,
    internal val queryBytes: ByteArray
)

object DnsWire {
    private const val HEADER_SIZE = 12
    private const val MAX_UDP_DNS_MESSAGE = 65535
    private const val FLAG_QR = 0x8000
    private const val FLAG_OPCODE = 0x7800
    private const val FLAG_TC = 0x0200
    private const val FLAG_RD = 0x0100
    private const val FLAG_CD = 0x0010
    private const val FLAG_RESERVED_Z = 0x0040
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
            (flags and FLAG_TC) != 0 || (flags and FLAG_RESERVED_Z) != 0 || questionCount != 1 ||
            answerCount != 0 || authorityCount != 0
        ) return null

        // Accept no additional record or one well-formed EDNS(0) OPT record.
        // Other additional RR types are not needed for the initial DNS filter.
        if (additionalCount > 1) return null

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

        if (labels.isEmpty() || offset + 4 > message.size) return null
        val qtype = u16(message, offset)
        val qclass = u16(message, offset + 2)
        if (qtype == 0 || qclass != 1) return null
        offset += 4
        val questionEnd = offset

        if (additionalCount == 1) {
            // OPT owner name must be the root label; OPT RR type is 41.
            if (offset + 11 > message.size || message[offset].toInt() != 0) return null
            offset++ // start of OPT TYPE field
            if (u16(message, offset) != 41) return null
            val udpPayloadSize = u16(message, offset + 2)
            if (udpPayloadSize < 512) return null
            // OPT TTL bytes: extended RCODE, version, then 16-bit flags.
            val ednsVersion = message[offset + 5].toInt() and 0xff
            if (ednsVersion != 0) return null
            val optionLength = u16(message, offset + 8)
            offset += 10 // TYPE + CLASS + TTL + RDLEN
            if (offset + optionLength != message.size) return null

            val optionsEnd = offset + optionLength
            while (offset < optionsEnd) {
                if (offset + 4 > optionsEnd) return null
                val dataLength = u16(message, offset + 2)
                offset += 4
                if (offset + dataLength > optionsEnd) return null
                offset += dataLength
            }
        }
        if (offset != message.size) return null

        val hostname = labels.joinToString(".").lowercase()
        // The response contains the question section only; the request OPT
        // record is not copied because this response advertises no EDNS data.
        val question = message.copyOfRange(HEADER_SIZE, questionEnd)
        return DnsQuestion(id, flags, hostname, qtype, qclass, question, message.copyOf())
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

    /** Returns SERVFAIL when an upstream resolver cannot be reached or validated. */
    fun serverFailure(question: DnsQuestion): ByteArray {
        val response = ByteArray(HEADER_SIZE + question.questionBytes.size)
        put16(response, 0, question.transactionId)
        val flags = FLAG_QR or FLAG_RA or
            (question.requestFlags and (FLAG_RD or FLAG_CD)) or 2
        put16(response, 2, flags)
        put16(response, 4, 1)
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
