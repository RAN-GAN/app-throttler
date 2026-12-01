package com.rangandale.appthrottler.vpn.flow

import com.rangandale.appthrottler.domain.model.AppRule
import com.rangandale.appthrottler.domain.model.NetworkOverride
import com.rangandale.appthrottler.domain.model.SimulationOverrides

/**
 * Decides which flows are refused. Network type and screen state are pushed in by the service
 * as they change; the packet threads only read.
 */
class FlowPolicy(
    private val rulesByUid: Map<Int, AppRule> = emptyMap(),
    blockedDomains: Collection<String> = emptyList(),
) {
    private val domains: Set<String> = blockedDomains.mapNotNull(::normalizeDomain).toSet()

    @Volatile private var realOnWifi: Boolean = false
    @Volatile private var realOnMobile: Boolean = false
    @Volatile private var realScreenOn: Boolean = true

    @Volatile var onWifi: Boolean = false
    @Volatile var onMobile: Boolean = false
    @Volatile var screenOn: Boolean = true

    @Volatile var overrides: SimulationOverrides = SimulationOverrides()
        set(value) {
            field = value
            applyEffectiveState()
        }

    fun updateRealNetwork(onWifi: Boolean, onMobile: Boolean) {
        realOnWifi = onWifi
        realOnMobile = onMobile
        if (overrides.network == NetworkOverride.NONE) {
            this.onWifi = onWifi
            this.onMobile = onMobile
        }
    }

    fun updateRealScreen(screenOn: Boolean) {
        realScreenOn = screenOn
        if (!overrides.pretendScreenOff) {
            this.screenOn = screenOn
        }
    }

    private fun applyEffectiveState() {
        when (overrides.network) {
            NetworkOverride.NONE -> {
                onWifi = realOnWifi
                onMobile = realOnMobile
            }
            NetworkOverride.WIFI -> {
                onWifi = true
                onMobile = false
            }
            NetworkOverride.MOBILE -> {
                onWifi = false
                onMobile = true
            }
        }
        screenOn = if (overrides.pretendScreenOff) false else realScreenOn
    }

    /**
     * Domain rules work on host names, which encrypted DNS (DNS-over-TLS, "Private DNS") hides.
     * While any domain is blocked, DNS-over-TLS is refused so the system resolver falls back to
     * plain DNS, as it does in its default automatic mode.
     */
    val refusesEncryptedDns: Boolean get() = domains.isNotEmpty()

    val hasRules: Boolean get() = rulesByUid.values.any { it.block } || domains.isNotEmpty()

    /** Whether flows of [uid] are refused right now. Unknown apps are never blocked. */
    fun blocks(uid: Int): Boolean = blockReason(uid) != null

    /** Human-readable reason why [uid] is currently blocked, or null if it is allowed. */
    fun blockReason(uid: Int): String? {
        val rule = rulesByUid[uid] ?: return null
        if (!rule.block) return null
        if (rule.onlyWhenScreenOff && screenOn) return null
        val networkReason = when {
            onWifi -> if (!rule.blockOnWifi) return null else if (!rule.blockOnMobile) "App blocked on Wi-Fi (Wi-Fi-only)" else "App blocked on Wi-Fi"
            onMobile -> if (!rule.blockOnMobile) return null else if (!rule.blockOnWifi) "App blocked on mobile (mobile-only)" else "App blocked on mobile"
            // Some other transport (e.g. Ethernet): block only apps that are blocked everywhere.
            else -> if (rule.blockOnWifi && rule.blockOnMobile) "App blocked on this network" else return null
        }
        return if (rule.onlyWhenScreenOff) "$networkReason while screen was off" else networkReason
    }

    /** Whether [hostname] is a blocked domain or a subdomain of one. */
    fun blocksDomain(hostname: String): Boolean = matchedDomain(hostname) != null

    /** The blocked domain rule that matched [hostname], or null if [hostname] is allowed. */
    fun matchedDomain(hostname: String): String? {
        if (domains.isEmpty()) return null
        var name = normalizeDomain(hostname) ?: return null
        while (true) {
            if (name in domains) return name
            val dot = name.indexOf('.')
            if (dot < 0) return null
            name = name.substring(dot + 1)
        }
    }

    companion object {
        const val MAX_BLOCKED_DOMAINS = 10_000
        private val WHITESPACE = Regex("\\s+")
        private val LOOPBACK_HOSTS = setOf("localhost.localdomain")

        /** Lower-cases a user-entered domain and strips wildcards, schemes, paths and dots. */
        fun normalizeDomain(input: String): String? {
            val name = input.trim().lowercase()
                .substringAfter("://")
                .substringBefore('/')
                .substringBefore(':')
                .removePrefix("*.")
                .trim('.')
            return name.takeIf { it.isNotEmpty() && it.none(Char::isWhitespace) }
        }

        /**
         * Parses hosts files (`0.0.0.0 example.com`), plain domain lists, or AdBlock rules
         * (`||example.com^`), ignoring `#`/`!` comments and blanks, deduplicating, and capping
         * total blocked domains at [maxTotal].
         */
        fun parseBlocklist(
            lines: Sequence<String>,
            existingDomains: Set<String> = emptySet(),
            maxTotal: Int = MAX_BLOCKED_DOMAINS,
        ): DomainImportResult {
            val remainingCapacity = (maxTotal - existingDomains.size).coerceAtLeast(0)
            val added = LinkedHashSet<String>()
            var skipped = 0

            for (rawLine in lines) {
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty() || trimmed.startsWith('#') || trimmed.startsWith('!') || trimmed.startsWith('[')) {
                    continue
                }
                if (trimmed.startsWith("@@") || "##" in trimmed || "#@#" in trimmed || "#?#" in trimmed) {
                    skipped++
                    continue
                }
                val content = trimmed.substringBefore('#').trim()
                if (content.isEmpty()) continue

                val candidates = extractCandidates(content)
                if (candidates.isEmpty()) {
                    skipped++
                    continue
                }
                for (candidate in candidates) {
                    val domain = normalizeDomain(candidate)
                    val isValid = domain != null &&
                        '.' in domain &&
                        !domain.all { it.isDigit() || it == '.' } &&
                        domain !in LOOPBACK_HOSTS
                    if (!isValid || domain in existingDomains || domain in added || added.size >= remainingCapacity) {
                        skipped++
                    } else {
                        added.add(domain!!)
                    }
                }
            }
            return DomainImportResult(toAdd = added.toList(), skipped = skipped)
        }

        private fun extractCandidates(line: String): List<String> {
            if (line.startsWith("@@") || "##" in line || "#@#" in line || "#?#" in line) {
                return emptyList()
            }
            if (line.startsWith("||")) {
                val rule = line.removePrefix("||").substringBefore('^').substringBefore('$')
                return listOf(rule)
            }
            val parts = line.split(WHITESPACE)
            return when {
                parts.size >= 2 && isHostIp(parts[0]) -> parts.drop(1)
                parts.size == 1 -> parts
                else -> emptyList()
            }
        }

        private fun isHostIp(token: String): Boolean =
            ':' in token || token.all { it.isDigit() || it == '.' }
    }
}

data class DomainImportResult(
    val toAdd: List<String>,
    val skipped: Int,
)
