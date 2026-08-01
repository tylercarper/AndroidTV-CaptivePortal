package com.hotelwifi.discovery

import java.net.URI

/**
 * Outcome of probing one [Candidate] (SPEC §5.2). [verdict] is derived by [score] from the raw HTTP
 * response so the scoring rules are pure and unit-testable.
 */
data class ProbeResult(
    val candidate: Candidate,
    val verdict: Verdict,
    /** The URL to actually open — the redirect target when present, else the probed URL. */
    val portalUrl: String?,
    val statusCode: Int? = null,
    val error: String? = null,
) {
    enum class Verdict {
        /** Looks like a captive-portal login page — a winner. */
        PORTAL,

        /** HTTP 204 / no-content — the network is clear here, no portal at this candidate. */
        CLEAR,

        /** Reached the host but it doesn't look like a portal (e.g. a 200 that's clearly not login). */
        NO_PORTAL,

        /** Couldn't reach it (timeout, connection refused, DNS). */
        UNREACHABLE,
    }

    val isPortal: Boolean get() = verdict == Verdict.PORTAL

    companion object {
        /** Bodies shorter than this that contain a form still count; used only as a sanity cap. */
        private const val BODY_SNIPPET_MAX = 4096

        /**
         * Score a raw HTTP response into a [ProbeResult] (SPEC §5.2). Pure — no I/O.
         *
         * Rules:
         *  - 204 (any body) → CLEAR. The canonical "no captive portal" signal.
         *  - 3xx to a *different host* → PORTAL, targeting the redirect location.
         *  - 2xx whose body looks like a login page (has a <form>, password field, or portal-ish
         *    markers) → PORTAL.
         *  - other 2xx → NO_PORTAL.
         *  - null status (transport failure) → UNREACHABLE.
         */
        fun score(
            candidate: Candidate,
            statusCode: Int?,
            locationHeader: String?,
            bodySnippet: String?,
            transportError: String? = null,
        ): ProbeResult {
            if (transportError != null || statusCode == null) {
                return ProbeResult(
                    candidate, Verdict.UNREACHABLE, portalUrl = null,
                    statusCode = statusCode, error = transportError,
                )
            }

            // 204 = the probe endpoint answered "no content" — internet is clear here.
            if (statusCode == 204) {
                return ProbeResult(candidate, Verdict.CLEAR, portalUrl = null, statusCode = 204)
            }

            // Redirect to a different host is the classic portal interception.
            if (statusCode in 300..399 && !locationHeader.isNullOrBlank()) {
                val target = resolve(candidate.url, locationHeader)
                if (target != null && differentHost(candidate.url, target)) {
                    return ProbeResult(candidate, Verdict.PORTAL, portalUrl = target, statusCode = statusCode)
                }
                // Same-host redirect (e.g. http→https of the same page): treat as a portal too, since
                // a bare gateway/probe rarely legitimately redirects to itself unless it's a portal.
                if (target != null) {
                    return ProbeResult(candidate, Verdict.PORTAL, portalUrl = target, statusCode = statusCode)
                }
            }

            if (statusCode in 200..299) {
                val body = bodySnippet?.take(BODY_SNIPPET_MAX)?.lowercase().orEmpty()
                if (looksLikeLogin(body)) {
                    return ProbeResult(candidate, Verdict.PORTAL, portalUrl = candidate.url, statusCode = statusCode)
                }
                return ProbeResult(candidate, Verdict.NO_PORTAL, portalUrl = null, statusCode = statusCode)
            }

            return ProbeResult(candidate, Verdict.NO_PORTAL, portalUrl = null, statusCode = statusCode)
        }

        private fun looksLikeLogin(bodyLower: String): Boolean {
            if (bodyLower.isEmpty()) return false
            val markers = listOf(
                "<form",
                "type=\"password\"",
                "type='password'",
                "name=\"username\"",
                "captive",
                "sign in",
                "log in",
                "login",
                "terms",
                "accept",
                "room number",
                "last name",
            )
            return markers.any { it in bodyLower }
        }

        private fun resolve(base: String, location: String): String? = runCatching {
            URI(base).resolve(location).toString()
        }.getOrNull()

        private fun differentHost(a: String, b: String): Boolean = runCatching {
            !URI(a).host.equals(URI(b).host, ignoreCase = true)
        }.getOrDefault(true)
    }
}
