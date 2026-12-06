package com.adzero.app

sealed interface DnsFilterResult {
    data class Respond(val packet: ByteArray) : DnsFilterResult
    data class Forward(val question: DnsQuestion) : DnsFilterResult
    data object Drop : DnsFilterResult
}

/**
 * Pure decision layer joining DNS parsing to domain policy.
 * It does not perform network I/O; Forward must be handled by a separately
 * tested upstream transport, never silently discarded.
 */
class DnsFilterEngine(
    private val policy: DomainPolicy,
    private val enabledCategories: Set<FilterCategory> = FilterCategory.values().toSet()
) {
    fun process(queryPacket: ByteArray): DnsFilterResult {
        val question = DnsWire.parseQuery(queryPacket) ?: return DnsFilterResult.Drop
        return when (policy.evaluate(question.hostname, enabledCategories)) {
            DomainDecision.BLOCK -> DnsFilterResult.Respond(DnsWire.blockedNxDomain(question))
            DomainDecision.ALLOW, DomainDecision.NO_MATCH -> DnsFilterResult.Forward(question)
        }
    }
}
