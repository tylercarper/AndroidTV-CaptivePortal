package com.hotelwifi.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL

/**
 * Real [NetworkFacts] backed by ConnectivityManager, reading over a specific portal [network]
 * (SPEC §3/§5.1). Probes and the generate_204 request are opened via `network.openConnection` so
 * they travel the portal Wi-Fi even when another network (e.g. ethernet) is the system default.
 */
class AndroidNetworkFacts(
    context: Context,
    private val network: Network,
    override val ssid: String? = null,
) : NetworkFacts {

    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    override val gatewayIp: String?
        get() = runCatching {
            val lp = cm.getLinkProperties(network) ?: return null
            // The default route's gateway (0.0.0.0/0) is the portal gateway.
            lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
                ?.gateway?.hostAddress
        }.getOrNull()

    override suspend fun generate204Redirect(): String? = runCatching {
        val url = URL(GENERATE_204_URL)
        val conn = network.openConnection(url) as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            when (conn.responseCode) {
                204 -> null // no portal: the probe truly reached the internet
                in 300..399 -> conn.getHeaderField("Location")
                else -> null
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /** A prober that routes every probe over [network] (SPEC §3). */
    fun prober(): HttpProber = UrlHttpProber(
        openConnection = { url -> network.openConnection(url) as HttpURLConnection },
    )

    companion object {
        // AOSP uses this HTTP endpoint on R+ (SPEC §5.1). Plain http:// so a portal can intercept it.
        const val GENERATE_204_URL = "http://connectivitycheck.gstatic.com/generate_204"
        private const val TIMEOUT_MS = 4000
    }
}
