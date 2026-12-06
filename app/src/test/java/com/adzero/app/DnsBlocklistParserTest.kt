package com.adzero.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DnsBlocklistParserTest {
    @Test fun parsesExactDnsRulesDomainsAndHostsEntries() {
        val parsed = DnsBlocklistParser.parse("""
            ! comment
            ||ads.example^
            tracker.example
            0.0.0.0 malware.example
            127.0.0.1 another.example
        """.trimIndent())
        assertEquals(setOf("ads.example", "tracker.example", "malware.example", "another.example"), parsed.blockedDomains)
        assertEquals(emptySet<String>(), parsed.allowedDomains)
    }

    @Test fun allowRulesAreSeparatedAndWinWithinTheList() {
        val parsed = DnsBlocklistParser.parse("""
            ||ads.example^
            @@||safe.ads.example^
            ||safe.ads.example^
        """.trimIndent())
        assertEquals(setOf("ads.example"), parsed.blockedDomains)
        assertEquals(setOf("safe.ads.example"), parsed.allowedDomains)
    }

    @Test fun ignoresUnsupportedAndMalformedRulesInsteadOfGuessing() {
        val parsed = DnsBlocklistParser.parse("""
            ||*.wild.example^
            /tracking.*/
            ||bad..example^
            ||good.example^${'
        """.trimIndent())
        assertEquals(emptySet<String>(), parsed.blockedDomains)
        assertEquals(4, parsed.ignoredRules)
    }

    @Test fun matchingIsCaseNormalized() {
        val parsed = DnsBlocklistParser.parse("||ADS.Example^")
        assertFalse(parsed.blockedDomains.contains("ADS.Example"))
        assertEquals(setOf("ads.example"), parsed.blockedDomains)
    }
}
}third-party
        """.trimIndent())
        assertEquals(emptySet<String>(), parsed.blockedDomains)
        assertEquals(4, parsed.ignoredRules)
    }

    @Test fun matchingIsCaseNormalized() {
        val parsed = DnsBlocklistParser.parse("||ADS.Example^")
        assertFalse(parsed.blockedDomains.contains("ADS.Example"))
        assertEquals(setOf("ads.example"), parsed.blockedDomains)
    }
}
