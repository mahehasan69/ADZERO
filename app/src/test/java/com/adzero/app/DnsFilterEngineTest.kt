package com.adzero.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsFilterEngineTest {
    private fun query(host: String): ByteArray {
        val name = ArrayList<Byte>()
        host.split(".").forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            name.add(bytes.size.toByte())
            bytes.forEach(name::add)
        }
        name.add(0)
        val packet = ByteArray(12 + name.size + 4)
        packet[0] = 0x12
        packet[1] = 0x34
        packet[2] = 1
        packet[5] = 1
        name.forEachIndexed { index, byte -> packet[12 + index] = byte }
        val q = 12 + name.size
        packet[q + 1] = 1
        packet[q + 3] = 1
        return packet
    }

    private val engine = DnsFilterEngine(
        DomainPolicy(
            blockedDomains = mapOf(
                FilterCategory.ADVERTISING to setOf("ads.example"),
                FilterCategory.MALWARE to setOf("malware.test")
            ),
            allowedDomains = setOf("trusted.ads.example")
        )
    )

    @Test fun blockedDomainReturnsNegativeDnsResponse() {
        val result = engine.process(query("cdn.ads.example"))
        assertTrue(result is DnsFilterResult.Respond)
        val response = (result as DnsFilterResult.Respond).packet
        assertEquals(3, response[3].toInt() and 0x0f)
    }

    @Test fun allowedAndUnlistedDomainsMustBeForwarded() {
        assertTrue(engine.process(query("trusted.ads.example")) is DnsFilterResult.Forward)
        assertTrue(engine.process(query("www.example.org")) is DnsFilterResult.Forward)
    }

    @Test fun malformedPacketsAreDroppedExplicitly() {
        assertEquals(DnsFilterResult.Drop, engine.process(byteArrayOf(1, 2, 3)))
    }
}
