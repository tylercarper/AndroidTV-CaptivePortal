package com.hotelwifi.discovery

/**
 * A single portal-URL guess produced by the [CandidateGenerator] (SPEC §5.1). The [source] sets a
 * base [rank]; lower rank = tried earlier. The prober tries them in rank order but concurrently.
 */
data class Candidate(
    val url: String,
    val source: Source,
) {
    /** Lower is tried first. Ranked by how much we trust the source (SPEC §5.1). */
    val rank: Int get() = source.rank

    enum class Source(val rank: Int) {
        /** ConnectivityManager.EXTRA_CAPTIVE_PORTAL_URL from the sign-in intent — highest trust. */
        INTENT_EXTRA(0),

        /** A hit we recorded for this SSID/BSSID on a previous visit (self-collection, SPEC §5.4). */
        REMEMBERED(1),

        /** The Location header from a generate_204 probe redirect (SPEC §5.1 #2). */
        GENERATE_204_REDIRECT(2),

        /** The DHCP/route default gateway → http://<gateway>/ (SPEC §5.1 #3). */
        GATEWAY(3),

        /** Expanded from a bundled portals.json match (chain domain / template) (SPEC §5.1 #4/#6). */
        PORTAL_DIRECTORY(4),

        /** A common bare gateway/portal IP guess (SPEC §5.1 #5). */
        BARE_IP(5),
    }
}
