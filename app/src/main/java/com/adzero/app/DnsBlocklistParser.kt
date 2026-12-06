package com.adzero.app

data class ParsedDnsBlocklist(
    val blockedDomains: Set<String>,
    val allowedDomains: Set<String>,
    val ignoredRules: Int
)

/**
 * Deliberately supports only exact-domain DNS rules and hosts-file entries.
 * Unsupported wildcard, regex, cosmetic and modifier rules are ignored rather
 * than approximated, preventing accidental overblocking.
 */
object DnsBlocklistParser {
    private const val MAX_RULES = 300_000

    fun parse(text: String): ParsedDnsBlocklist {
        val blocked = LinkedHashSet<String>()
        val allowed = LinkedHashSet<String>()
        var ignored = 0
        var seen = 0

        for (raw in text.lineSequence()) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty() || line.startsWith('!')) continue
            if (++seen > MAX_RULES) throw IllegalArgumentException("Blocklist exceeds $MAX_RULES rules")

            val exception = line.startsWith("@@||")
            val rule = if (exception) line.removePrefix("@@") else line
            val domain = when {
                rule.startsWith("||") && rule.endsWith("^") && !rule.drop(2).dropLast(1).contains('*') ->
                    rule.substring(2, rule.length - 1)
                else -> parseHostsOrDomain(rule)
            }

            if (domain == null || !isValidDomain(domain)) {
                ignored++
                continue
            }
            val normalizedDomain = domain.lowercase()\n            if (exception) allowed.add(normalizedDomain) else blocked.add(normalizedDomain)
        }
        blocked.removeAll(allowed)
        return ParsedDnsBlocklist(blocked, allowed, ignored)
    }

    private fun parseHostsOrDomain(line: String): String? {
        val fields = line.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (fields.isEmpty()) return null
        if (fields.size == 1) return fields[0]
        if (fields.size >= 2 && (fields[0] == "0.0.0.0" || fields[0] == "127.0.0.1" || fields[0] == "::")) {
            return fields.getOrNull(1)
        }
        return null
    }

    private fun isValidDomain(value: String): Boolean {
        if (value.length !in 3..253 || value.startsWith('.') || value.endsWith('.')) return false
        val labels = value.lowercase().split('.')
        return labels.size >= 2 && labels.all { label ->
            label.length in 1..63 &&
                label.first().isLetterOrDigit() &&
                label.last().isLetterOrDigit() &&
                label.all { it.isLetterOrDigit() || it == '-' }
        }
    }
}
