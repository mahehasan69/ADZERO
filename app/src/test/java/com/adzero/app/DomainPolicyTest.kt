package com.adzero.app

import org.junit.Assert.assertEquals
import org.junit.Test

class DomainPolicyTest {
    private val policy = DomainPolicy(
        blockedDomains = mapOf(
            FilterCategory.ADVERTISING to setOf("ads.example", "banner.test"),
            FilterCategory.MALWARE to setOf("bad.test")
        ),
        allowedDomains = setOf("safe.ads.example")
    )

    @Test fun blocksExactDomainAndSubdomain() {
        assertEquals(DomainDecision.BLOCK, policy.evaluate("ads.example"))
        assertEquals(DomainDecision.BLOCK, policy.evaluate("img.ads.example."))
    }

    @Test fun doesNotBlockSuffixLookalikes() {
        assertEquals(DomainDecision.NO_MATCH, policy.evaluate("notads.example"))
        assertEquals(DomainDecision.NO_MATCH, policy.evaluate("ads.example.evil"))
    }

    @Test fun allowRuleOverridesBlockRule() {
        assertEquals(DomainDecision.ALLOW, policy.evaluate("safe.ads.example"))
        assertEquals(DomainDecision.ALLOW, policy.evaluate("img.safe.ads.example"))
    }

    @Test fun categoriesCanBeDisabledIndividually() {
        assertEquals(
            DomainDecision.NO_MATCH,
            policy.evaluate("bad.test", enabledCategories = setOf(FilterCategory.ADVERTISING))
        )
    }

    @Test fun malformedHostnamesAreIgnored() {
        assertEquals(DomainDecision.NO_MATCH, policy.evaluate("https://ads.example/path"))
        assertEquals(DomainDecision.NO_MATCH, policy.evaluate("bad..example"))
        assertEquals(DomainDecision.NO_MATCH, policy.evaluate(""))
    }
}
