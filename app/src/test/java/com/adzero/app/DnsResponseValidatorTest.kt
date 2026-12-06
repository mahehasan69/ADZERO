package com.adzero.app

import org.junit.Assert.assertEquals
import org.junit.Test

class DnsResponseValidatorTest {
    private fun query(): ByteArray {
        val name = byteArrayOf(3, 97, 100, 115, 7, 101, 120, 97, 109, 112, 108, 101, 0)
        return ByteArray(12 + name.size + 4).also { packet ->
            packet[0] = 0x23
            packet[1] = 0x45
            packet[2] = 1
            packet[5] = 1
            name.copyInto(packet, 12)
            packet[12 + name.size + 1] = 1
            packet[12 + name.size + 3] = 1
        }
    }

    private fun response(query: ByteArray): ByteArray =
        query.copyOf().also {
            it[2] = 0x81.toByte()
            it[3] = 0x80.toByte()
        }

    @Test fun acceptsResponseWithMatchingIdAndQuestion() {
        val q = query()
        val question = DnsWire.parseQuery(q)!!
        assertEquals(DnsResponseStatus.VALID, DnsResponseValidator.validate(question, response(q)))
    }

    @Test fun rejectsWrongTransactionId() {
        val q = query()
        val question = DnsWire.parseQuery(q)!!
        val answer = response(q).also { it[1] = (it[1].toInt() xor 1).toByte() }
        assertEquals(DnsResponseStatus.INVALID, DnsResponseValidator.validate(question, answer))
    }

    @Test fun rejectsPacketThatIsNotAResponse() {
        val q = query()
        val question = DnsWire.parseQuery(q)!!
        assertEquals(DnsResponseStatus.INVALID, DnsResponseValidator.validate(question, q))
    }

    @Test fun rejectsQuestionMismatchAndWrongQuestionCount() {
        val q = query()
        val question = DnsWire.parseQuery(q)!!
        val changedName = response(q).also { it[13] = 'x'.code.toByte() }
        assertEquals(DnsResponseStatus.INVALID, DnsResponseValidator.validate(question, changedName))
        val wrongCount = response(q).also { it[5] = 2 }
        assertEquals(DnsResponseStatus.INVALID, DnsResponseValidator.validate(question, wrongCount))
    }

    @Test fun acceptsCaseInsensitiveQuestionName() {
        val q = query()
        val question = DnsWire.parseQuery(q)!!
        val mixedCase = response(q).also { it[14] = 'D'.code.toByte() }
        assertEquals(DnsResponseStatus.VALID, DnsResponseValidator.validate(question, mixedCase))
    }

    @Test fun reportsTruncatedResponseSeparately() {
        val q = query()
        val question = DnsWire.parseQuery(q)!!
        val truncated = response(q).also { it[2] = (it[2].toInt() or 0x02).toByte() }
        assertEquals(DnsResponseStatus.TRUNCATED, DnsResponseValidator.validate(question, truncated))
    }

    @Test fun rejectsShortReservedBitAndCompressedQuestionResponses() {
        val q = query()
        val question = DnsWire.parseQuery(q)!!
        assertEquals(DnsResponseStatus.INVALID, DnsResponseValidator.validate(question, ByteArray(8)))
        val reserved = response(q).also { it[2] = (it[2].toInt() or 0x40).toByte() }
        assertEquals(DnsResponseStatus.INVALID, DnsResponseValidator.validate(question, reserved))
        val compressed = response(q).also { it[12] = 0xc0.toByte() }
        assertEquals(DnsResponseStatus.INVALID, DnsResponseValidator.validate(question, compressed))
    }
}
