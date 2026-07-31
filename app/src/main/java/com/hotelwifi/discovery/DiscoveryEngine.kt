package com.hotelwifi.discovery

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select

/** Outcome of a discovery run. */
sealed interface DiscoveryOutcome {
    /** Found a portal — [url] is what to open in the WebView; [result] carries the detail. */
    data class Found(val url: String, val result: ProbeResult) : DiscoveryOutcome

    /** No candidate looked like a portal. [clear] is true if a generate_204-style probe came back
     *  clear, suggesting the network may already have internet. */
    data class NotFound(val clear: Boolean, val probed: Int) : DiscoveryOutcome
}

/**
 * The discovery engine (SPEC §5): generate candidates, probe them **in parallel** over the bound
 * network, and return the first strong portal hit — preferring higher-ranked sources when several
 * hit at once.
 *
 * "First hit wins, best-ranked preferred" is implemented by probing concurrently but resolving in
 * rank order: we await probes as a group and settle as soon as the best still-possible candidate is
 * decided. Concretely, we launch all probes, then consume results; the moment the lowest-rank
 * outstanding candidate is a PORTAL (or all better-ranked ones have resolved non-portal), we win.
 */
class DiscoveryEngine(
    private val generator: CandidateGenerator,
    private val prober: HttpProber,
) {

    suspend fun discover(intentUrl: String?, facts: NetworkFacts): DiscoveryOutcome = coroutineScope {
        val candidates = generator.generate(intentUrl, facts)
        if (candidates.isEmpty()) return@coroutineScope DiscoveryOutcome.NotFound(clear = false, probed = 0)

        // Probe all concurrently; each reports (index, result).
        val results = arrayOfNulls<ProbeResult>(candidates.size)
        val done = BooleanArray(candidates.size)
        val channels = candidates.mapIndexed { i, c ->
            i to async { i to prober.probe(c) }
        }.toMap().toMutableMap()

        var anyClear = false
        var probed = 0

        while (channels.isNotEmpty()) {
            val (i, result) = select { channels.values.forEach { d -> d.onAwait { it } } }
            channels.remove(i)
            results[i] = result
            done[i] = true
            probed++
            if (result.verdict == ProbeResult.Verdict.CLEAR) anyClear = true

            // Win as soon as the best-ranked *decided* candidate is a portal AND every better-ranked
            // candidate has already resolved (so we don't skip a higher-priority winner).
            val bestPortal = firstDecidedPortal(candidates, results, done)
            if (bestPortal != null) {
                channels.values.forEach { it.cancel() }
                val r = results[bestPortal]!!
                return@coroutineScope DiscoveryOutcome.Found(r.portalUrl ?: candidates[bestPortal].url, r)
            }
        }

        DiscoveryOutcome.NotFound(clear = anyClear, probed = probed)
    }

    /**
     * Returns the index of the highest-priority candidate that is a confirmed PORTAL *and* has no
     * still-undecided candidate ranked ahead of it. Candidates are pre-sorted by rank, so index order
     * == priority order.
     */
    private fun firstDecidedPortal(
        candidates: List<Candidate>,
        results: Array<ProbeResult?>,
        done: BooleanArray,
    ): Int? {
        for (i in candidates.indices) {
            if (!done[i]) return null // an equal-or-higher priority candidate is still outstanding
            if (results[i]?.isPortal == true) return i
        }
        return null
    }
}
