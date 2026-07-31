package com.hotelwifi.discovery

/**
 * Facts about the current network the generator needs. Abstracted so generation is unit-testable
 * without a device. The real implementation reads these from ConnectivityManager/WifiManager over
 * the bound portal network (SPEC §3/§5.1).
 */
interface NetworkFacts {
    /** Current Wi-Fi SSID, if known (may be null/redacted on newer Android — that's fine). */
    val ssid: String?

    /** Default gateway IP (from routes / DHCP), e.g. "192.168.1.1", or null. */
    val gatewayIp: String?

    /**
     * Fire the generate_204 probe and return the redirect Location if the network intercepted it,
     * else null (a real 204 → null). Runs over the bound network. (SPEC §5.1 #2)
     */
    suspend fun generate204Redirect(): String?
}

/** Persistence for winners recorded per network (self-collection loop, SPEC §5.4 — storage is #6). */
interface RememberedHits {
    /** URLs that previously worked for this SSID/BSSID key, best first. Empty if none. */
    fun urlsFor(ssid: String?): List<String>
}

/** No-op remembered-hits store until persistence lands (#6). */
object NoRememberedHits : RememberedHits {
    override fun urlsFor(ssid: String?): List<String> = emptyList()
}

/**
 * Fans out portal-URL candidates from all sources (SPEC §5.1), de-duplicated, in rank order. The
 * generator does the cheap work synchronously and awaits only the one network probe (generate_204).
 */
class CandidateGenerator(
    private val directory: PortalDirectory,
    private val remembered: RememberedHits = NoRememberedHits,
    private val bareIps: List<String> = DEFAULT_BARE_IPS,
) {

    suspend fun generate(
        intentUrl: String?,
        facts: NetworkFacts,
    ): List<Candidate> {
        val out = ArrayList<Candidate>()

        // 1. Intent extra — highest trust.
        intentUrl?.takeIf { it.isNotBlank() }?.let {
            out += Candidate(it, Candidate.Source.INTENT_EXTRA)
        }

        // 2. Remembered hits for this network.
        remembered.urlsFor(facts.ssid).forEach {
            out += Candidate(it, Candidate.Source.REMEMBERED)
        }

        // 3. generate_204 redirect.
        facts.generate204Redirect()?.takeIf { it.isNotBlank() }?.let {
            out += Candidate(it, Candidate.Source.GENERATE_204_REDIRECT)
        }

        // 4. Gateway IP.
        facts.gatewayIp?.takeIf { it.isNotBlank() }?.let { gw ->
            out += Candidate("http://$gw/", Candidate.Source.GATEWAY)
        }

        // 5. Portal directory (chain domains / templates), SSID-ranked.
        out += directory.candidatesFor(facts.ssid)

        // 6. Bare-IP guesses.
        bareIps.forEach { ip -> out += Candidate("http://$ip/", Candidate.Source.BARE_IP) }

        // De-dupe by URL keeping the best (lowest-rank) source, then sort by rank (stable).
        return out
            .groupBy { normalize(it.url) }
            .map { (_, group) -> group.minBy { it.rank } }
            .sortedBy { it.rank }
    }

    private fun normalize(url: String): String =
        url.trim().trimEnd('/').lowercase()

    companion object {
        /** Common gateway/portal IPs. 1.1.1.1 is a bare-IP probe, NOT a Nomadix address (SPEC §5.1). */
        val DEFAULT_BARE_IPS = listOf(
            "192.168.1.1",
            "192.168.0.1",
            "10.0.0.1",
            "172.16.0.1",
            "1.1.1.1",
        )
    }
}
