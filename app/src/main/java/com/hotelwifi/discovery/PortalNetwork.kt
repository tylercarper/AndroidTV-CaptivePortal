package com.hotelwifi.discovery

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Finds the captive-portal Wi-Fi [Network] and binds the process to it (SPEC §3).
 *
 * The portal network **lacks `NET_CAPABILITY_INTERNET`**, so a default request never matches it — the
 * request must drop INTERNET *and* VALIDATED and require Wi-Fi transport. `bindProcessToNetwork`
 * needs no special permission. Always [unbind] when leaving, or the whole process is stranded.
 */
class PortalNetwork(context: Context) {

    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var callback: ConnectivityManager.NetworkCallback? = null

    /**
     * Request the portal Wi-Fi network and bind the process to it. Returns the bound [Network], or
     * null if none appeared within [timeoutMs]. If we were launched via the portal intent, pass its
     * [Network] as [preferred] to skip the search.
     */
    suspend fun bind(preferred: Network? = null, timeoutMs: Long = 8000): Network? {
        if (preferred != null) {
            cm.bindProcessToNetwork(preferred)
            return preferred
        }
        val network = awaitPortalNetwork(timeoutMs) ?: return null
        cm.bindProcessToNetwork(network)
        return network
    }

    fun unbind() {
        cm.bindProcessToNetwork(null)
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null
    }

    private suspend fun awaitPortalNetwork(timeoutMs: Long): Network? =
        suspendCancellableCoroutine { cont ->
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                // The portal network has neither capability, so we must remove both (SPEC §3).
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                .build()

            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (cont.isActive) cont.resume(network)
                }

                // Fires when no matching network appears within the timeout — resolve null so the
                // caller doesn't hang (e.g. on a device with no captive Wi-Fi, like the emulator).
                override fun onUnavailable() {
                    if (cont.isActive) cont.resume(null)
                }
            }
            callback = cb
            runCatching { cm.requestNetwork(request, cb, timeoutMs.toInt()) }
                .onFailure { if (cont.isActive) cont.resume(null) }

            cont.invokeOnCancellation { runCatching { cm.unregisterNetworkCallback(cb) } }
        }
}
