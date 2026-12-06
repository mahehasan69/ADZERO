package com.adzero.app

enum class FilterCategory { ADVERTISING, TRACKING, MALWARE, PHISHING }
enum class DomainDecision { ALLOW, BLOCK, NO_MATCH }

/** Deterministic local policy: allow rules win; matching is label-boundary safe. */
class DomainPolicy(
    blockedDomains: Map<FilterCategory, Set<String>>,
    allowedDomains: Set<String> = emptySet()
) {
    private val blocked = blockedDomains.mapValues { (_, values) -> values.mapNotNull(::normalize).toSet() }
    private val allowed = allowedDomains.mapNotNull(::normalize).toSet()

    fun evaluate(hostname: String, enabledCategories: Set<FilterCategory> = FilterCategory.values().toSet()): DomainDecision {
        val host = normalize(hostname) ?: return DomainDecision.NO_MATCH
        if (allowed.any { host == it || host.endsWith(".$it") }) return DomainDecision.ALLOW
        val matches = enabledCategories.any { category ->
            blocked[category].orEmpty().any { host == it || host.endsWith(".$it") }
        }
        return if (matches) DomainDecision.BLOCK else DomainDecision.NO_MATCH
    }

    private fun normalize(value: String): String? {
        val host = value.trim().trimEnd('.').lowercase()
        if (host.isEmpty() || host.length > 253 || host.contains("://") ||
            host.any { it.isWhitespace() || it == '/' || it == ':' || it == '@' }
        ) return null
        val labels = host.split('.')
        if (labels.size < 2 || labels.any { label ->
                label.isEmpty() || label.length > 63 ||
                    !label.first().isLetterOrDigit() || !label.last().isLetterOrDigit() ||
                    label.any { !(it.isLetterOrDigit() || it == '-') }
            }) return null
        return host
    }
}
