package com.hotelwifi.discovery

import android.content.Context
import android.net.Network
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Ties the discovery pieces together for the UI (SPEC §5): bind the portal Wi-Fi network, load the
 * bundled directory, run the [DiscoveryEngine], and hand back an outcome. On success the caller opens
 * the winning URL in the D-pad WebView (§6). The caller must [release] the network binding when done
 * with the portal, or the process stays stranded off-network (SPEC §3).
 */
class DiscoveryController(private val context: Context) {

    private val portalNetwork = PortalNetwork(context)

    /**
     * Run discovery. [intentUrl] is the sign-in intent's EXTRA_CAPTIVE_PORTAL_URL if present;
     * [preferredNetwork] is the intent's Network if we were launched via the portal chooser.
     */
    suspend fun detect(
        intentUrl: String?,
        preferredNetwork: Network? = null,
    ): DiscoveryOutcome = withContext(Dispatchers.IO) {
        val network = portalNetwork.bind(preferredNetwork)
            ?: return@withContext DiscoveryOutcome.NotFound(clear = false, probed = 0)

        val directory = PortalDirectory.fromJson(loadPortalsJson())
        val facts = AndroidNetworkFacts(context, network)
        val generator = CandidateGenerator(directory)
        val engine = DiscoveryEngine(generator, facts.prober())
        engine.discover(intentUrl, facts)
    }

    /** Release the network binding (SPEC §3). Call when leaving the portal / on failure. */
    fun release() = portalNetwork.unbind()

    private fun loadPortalsJson(): String = runCatching {
        context.assets.open("portals.json").bufferedReader().use { it.readText() }
    }.getOrDefault("[]")
}
