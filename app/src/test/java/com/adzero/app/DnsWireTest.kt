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

    @Test fun rejectsResponsesAndUnsupportedAdditionalRecords() {
        val response = query()
        response[2] = 0x80.toByte()
        assertNull(DnsWire.parseQuery(response))

        val edns = query()
        edns[11] = 1
        assertNull(DnsWire.parseQuery(edns))
    }

    @Test fun rejectsCompressedQuestionNamesAndTrailingGarbage() {
        val compressed = query()
        compressed[12] = 0xc0.toByte()
        assertNull(DnsWire.parseQuery(compressed))

        val trailing = query() + byteArrayOf(0)
        assertNull(DnsWire.parseQuery(trailing))
    }

    @Test fun rejectsUnsupportedOpcodeAndNonInternetClass() {
        val opcode = query(flags = 0x0900)
        assertNull(DnsWire.parseQuery(opcode))

        val otherClass = query()
        otherClass[otherClass.size - 1] = 3
        assertNull(DnsWire.parseQuery(otherClass))
    }
}
