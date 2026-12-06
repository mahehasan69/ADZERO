package com.adzero.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MissedAdDomainValidationTest {
    @Test fun normalizesValidDomainNames() {
        assertEquals("ads.example.com", MissedAdIntelligence.normalizeDomain(" ADS.Example.COM. "))
    }

    @Test fun rejectsUrlsAndPaths() {
        assertNull(MissedAdIntelligence.normalizeDomain("https://ads.example.com/path"))
        assertNull(MissedAdIntelligence.normalizeDomain("ads.example.com/path"))
    }

    @Test fun rejectsMalformedAndSingleLabelNames() {
        assertNull(MissedAdIntelligence.normalizeDomain("bad..example"))
        assertNull(MissedAdIntelligence.normalizeDomain("localhost"))
        assertNull(MissedAdIntelligence.normalizeDomain("-bad.example"))
    }
}
