package com.hotelwifi.discovery

import java.net.HttpURLConnection
import java.net.URL

/**
 * Issues one HTTP probe and returns a scored [ProbeResult]. Abstracted so the engine is testable
 * with a fake, and so the real implementation can route the connection over a specific
 * [android.net.Network] (SPEC §3 — probes run over the *bound* portal network).
 */
interface HttpProber {
    suspend fun probe(candidate: Candidate): ProbeResult
}

/**
 * Real prober. Opens the connection via [openConnection] (which the host wires to
 * `network.openConnection(url)` so traffic goes over the portal Wi-Fi), disables redirect following
 * so we can read the Location header ourselves (SPEC §5.2), and uses short timeouts (a hotel LAN is
 * fast; dead candidates should fail quick).
 */
class UrlHttpProber(
    private val timeoutMs: Int = 4000,
    /** Opens a connection for [url]. Default is a plain connection; the host overrides to bind it. */
    private val openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : HttpProber {

    override suspend fun probe(candidate: Candidate): ProbeResult {
        val url = runCatching { URL(candidate.url) }.getOrNull()
            ?: return ProbeResult(candidate, ProbeResult.Verdict.UNREACHABLE, null, error = "bad url")

        var conn: HttpURLConnection? = null
        return try {
            conn = openConnection(url).apply {
                instanceFollowRedirects = false
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                // A desktop-ish UA — some portals serve nothing to unknown agents.
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val status = conn.responseCode
            val location = conn.getHeaderField("Location")
            val body = if (status in 200..299) readSnippet(conn) else null
            ProbeResult.score(candidate, status, location, body)
        } catch (e: Exception) {
            ProbeResult(candidate, ProbeResult.Verdict.UNREACHABLE, null, error = e.message)
        } finally {
            conn?.disconnect()
        }
    }

    private fun readSnippet(conn: HttpURLConnection): String? = runCatching {
        conn.inputStream.use { input ->
            val buf = ByteArray(SNIPPET_BYTES)
            var off = 0
            while (off < SNIPPET_BYTES) {
                val n = input.read(buf, off, SNIPPET_BYTES - off)
                if (n < 0) break
                off += n
            }
            String(buf, 0, off, Charsets.UTF_8)
        }
    }.getOrNull()

    companion object {
        private const val SNIPPET_BYTES = 4096
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 11; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36"
    }
}
