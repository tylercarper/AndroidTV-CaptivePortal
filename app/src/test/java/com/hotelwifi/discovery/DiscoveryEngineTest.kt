package com.hotelwifi.discovery

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Built as objects (not JSON) because org.json is stubbed in JVM unit tests; JSON parsing itself is
// covered by an on-device test (PortalDirectoryParsingTest in androidTest).
private val SEED_DIRECTORY = PortalDirectory(
    listOf(
        PortalEntry("marriott", "Marriott", listOf("marriott"), listOf("http://marriottwifi.com/"), 0.5, "2026-07"),
        PortalEntry("hilton", "Hilton", listOf("hilton"), listOf("http://hiltonwifi.com/"), 0.5, "2026-07"),
    ),
)

private class FakeFacts(
    override val ssid: String? = null,
    override val gatewayIp: String? = null,
    private val redirect: String? = null,
) : NetworkFacts {
    override suspend fun generate204Redirect(): String? = redirect
}

/** A prober that returns a canned verdict per URL, with an optional artificial delay. */
private class FakeProber(
    private val verdicts: Map<String, ProbeResult.Verdict>,
    private val delays: Map<String, Long> = emptyMap(),
) : HttpProber {
    val probed = mutableListOf<String>()
    override suspend fun probe(candidate: Candidate): ProbeResult {
        probed += candidate.url
        delays[candidate.url]?.let { delay(it) }
        val v = verdicts[candidate.url] ?: ProbeResult.Verdict.UNREACHABLE
        val portalUrl = if (v == ProbeResult.Verdict.PORTAL) candidate.url else null
        return ProbeResult(candidate, v, portalUrl)
    }
}

class DiscoveryEngineTest {

    private fun generator() = CandidateGenerator(SEED_DIRECTORY)

    @Test
    fun intent_url_ranks_first_and_wins() = runTest {
        val prober = FakeProber(
            verdicts = mapOf(
                "http://intent.example/portal" to ProbeResult.Verdict.PORTAL,
                "http://marriottwifi.com/" to ProbeResult.Verdict.PORTAL,
            ),
        )
        val engine = DiscoveryEngine(generator(), prober)
        val outcome = engine.discover("http://intent.example/portal", FakeFacts(ssid = "Marriott_Guest"))

        assertTrue(outcome is DiscoveryOutcome.Found)
        assertEquals("http://intent.example/portal", (outcome as DiscoveryOutcome.Found).url)
    }

    @Test
    fun higher_ranked_source_preferred_even_if_slower() = runTest {
        // Gateway (rank 3) is a portal but slow; a bare IP (rank 5) is a portal but fast.
        // The engine must still return the gateway — higher priority wins.
        val prober = FakeProber(
            verdicts = mapOf(
                "http://192.168.1.1/" to ProbeResult.Verdict.PORTAL, // gateway
                "http://1.1.1.1/" to ProbeResult.Verdict.PORTAL,     // bare ip
            ),
            delays = mapOf(
                "http://192.168.1.1/" to 100, // gateway slower
                "http://1.1.1.1/" to 1,       // bare ip fast
            ),
        )
        val engine = DiscoveryEngine(generator(), prober)
        val outcome = engine.discover(intentUrl = null, FakeFacts(gatewayIp = "192.168.1.1"))

        assertTrue(outcome is DiscoveryOutcome.Found)
        assertEquals("http://192.168.1.1/", (outcome as DiscoveryOutcome.Found).url)
    }

    @Test
    fun generate204_redirect_becomes_a_candidate() = runTest {
        val prober = FakeProber(
            verdicts = mapOf("http://portal.from204.example/" to ProbeResult.Verdict.PORTAL),
        )
        val engine = DiscoveryEngine(generator(), prober)
        val outcome = engine.discover(
            intentUrl = null,
            FakeFacts(redirect = "http://portal.from204.example/"),
        )
        assertTrue(outcome is DiscoveryOutcome.Found)
        assertEquals("http://portal.from204.example/", (outcome as DiscoveryOutcome.Found).url)
    }

    @Test
    fun no_portal_anywhere_returns_not_found_and_reports_clear() = runTest {
        val prober = FakeProber(
            verdicts = mapOf("http://1.1.1.1/" to ProbeResult.Verdict.CLEAR),
            // everything else defaults to UNREACHABLE
        )
        val engine = DiscoveryEngine(generator(), prober)
        val outcome = engine.discover(intentUrl = null, FakeFacts())

        assertTrue(outcome is DiscoveryOutcome.NotFound)
        assertTrue((outcome as DiscoveryOutcome.NotFound).clear)
    }

    @Test
    fun ssid_match_orders_directory_candidates() = runTest {
        val cands = generator().generate(null, FakeFacts(ssid = "Hilton Honors"))
        val directoryUrls = cands.filter { it.source == Candidate.Source.PORTAL_DIRECTORY }.map { it.url }
        // Hilton entry (SSID match) should come before Marriott among directory candidates.
        assertTrue(directoryUrls.indexOf("http://hiltonwifi.com/") < directoryUrls.indexOf("http://marriottwifi.com/"))
    }
}
