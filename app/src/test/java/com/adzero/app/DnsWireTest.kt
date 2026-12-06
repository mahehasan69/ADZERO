package com.adzero.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsWireTest {
    private fun query(host: String = "ads.example", id: Int = 0x4a2b, flags: Int = 0x0100): ByteArray {
        val labels = host.split(".")
        val name = ArrayList<Byte>()
        labels.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            name.add(bytes.size.toByte())
            bytes.forEach(name::add)
        }
        name.add(0)
        val q = ByteArray(12 + name.size + 4)
        q[0] = (id ushr 8).toByte()
        q[1] = id.toByte()
        q[2] = (flags ushr 8).toByte()
        q[3] = flags.toByte()
        q[5] = 1
        name.forEachIndexed { i, b -> q[12 + i] = b }
        val p = 12 + name.size
        q[p + 1] = 1 // A
        q[p + 3] = 1 // IN
        return q
    }

    @Test fun parsesStandardAQuery() {
        val parsed = DnsWire.parseQuery(query())
        assertEquals(0x4a2b, parsed?.transactionId)
        assertEquals("ads.example", parsed?.hostname)
        assertEquals(1, parsed?.recordType)
        assertEquals(1, parsed?.recordClass)
    }

    @Test fun buildsNxDomainWithMatchingIdAndQuestion() {
        val request = query()
        val parsed = DnsWire.parseQuery(request)!!
        val response = DnsWire.blockedNxDomain(parsed)

        assertEquals(request[0], response[0])
        assertEquals(request[1], response[1])
        assertEquals(1, response[5].toInt() and 0xff)
        assertEquals(3, response[3].toInt() and 0x0f)
        assertTrue((response[2].toInt() and 0x80) != 0) // QR
        assertArrayEquals(request.copyOfRange(12, request.size), response.copyOfRange(12, response.size))
        assertEquals(0, response[6].toInt() or response[7].toInt() or response[8].toInt() or response[9].toInt())
    }

    @Test fun rejectsTruncatedAndInvalidQuestionCounts() {
        assertNull(DnsWire.parseQuery(byteArrayOf(1, 2, 3)))
        val invalid = query()
        invalid[5] = 2
        assertNull(DnsWire.parseQuery(invalid))
    }

    private fun withEdnsOpt(): ByteArray {
        val base = query()
        val opt = byteArrayOf(
            0,             // root owner
            0, 41,         // OPT type
            4, 0,          // UDP payload size 1024
            0, 0, 0, 0,    // extended RCODE, version, flags
            0, 0           // option data length
        )
        val result = base + opt
        result[11] = 1
        return result
    }

    @Test fun acceptsWellFormedEdnsAndDoesNotEchoOptIntoResponse() {
        val request = withEdnsOpt()
        val parsed = DnsWire.parseQuery(request)
        assertEquals("ads.example", parsed?.hostname)

        val response = DnsWire.blockedNxDomain(parsed!!)
        assertEquals(0, response[10].toInt() or response[11].toInt())
        assertEquals(request.size - 11, response.size)
        assertArrayEquals(
            request.copyOfRange(12, request.size - 11),
            response.copyOfRange(12, response.size)
        )
    }

    @Test fun rejectsResponsesAndMalformedAdditionalRecords() {
        val response = query()
        response[2] = 0x80.toByte()
        assertNull(DnsWire.parseQuery(response))

        val wrongOptType = withEdnsOpt()
        wrongOptType[wrongOptType.size - 10] = 0
        wrongOptType[wrongOptType.size - 9] = 1
        assertNull(DnsWire.parseQuery(wrongOptType))

        val truncatedOption = withEdnsOpt() + byteArrayOf(0)
        assertNull(DnsWire.parseQuery(truncatedOption))
    }

    @Test fun rejectsCompressedQuestionNamesAndTrailingGarbage() {
        val compressed = query()
        compressed[12] = 0xc0.toByte()
        assertNull(DnsWire.parseQuery(compressed))

        val trailing = query() + byteArrayOf(0)
        assertNull(DnsWire.parseQuery(trailing))
    }

    @Test fun rejectsUnsupportedOpcodeReservedBitAndNonInternetClass() {
        val opcode = query(flags = 0x0900)
        assertNull(DnsWire.parseQuery(opcode))

        val reservedBit = query()
        reservedBit[2] = (reservedBit[2].toInt() or 0x40).toByte()
        assertNull(DnsWire.parseQuery(reservedBit))

        val otherClass = query()
        otherClass[otherClass.size - 1] = 3
        assertNull(DnsWire.parseQuery(otherClass))
    }
}
