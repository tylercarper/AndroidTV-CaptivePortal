package com.hotelwifi.discovery

import org.json.JSONArray

/**
 * One entry in the bundled `portals.json` seed set (SPEC §5.3). The full directory-browsing UI and a
 * richer dataset are issue #5; the engine only needs to read entries to seed candidates.
 *
 * `confidence`/`lastVerified` influence probe *order*, never gate — a low-confidence entry is still
 * tried if nothing better wins (SPEC §5.3).
 */
data class PortalEntry(
    val id: String,
    val label: String,
    /** SSID substrings that hint this entry applies (case-insensitive). Empty = always a candidate. */
    val ssidHints: List<String>,
    /** Concrete portal URLs to try. */
    val urls: List<String>,
    val confidence: Double,
    val lastVerified: String?,
) {
    companion object {
        fun parseAll(json: String): List<PortalEntry> = runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PortalEntry(
                    id = o.getString("id"),
                    label = o.optString("label", o.getString("id")),
                    ssidHints = o.optJSONArray("ssidHints")?.let { a ->
                        (0 until a.length()).map { a.getString(it) }
                    } ?: emptyList(),
                    urls = o.optJSONArray("urls")?.let { a ->
                        (0 until a.length()).map { a.getString(it) }
                    } ?: emptyList(),
                    confidence = o.optDouble("confidence", 0.5),
                    lastVerified = o.optString("lastVerified").ifBlank { null },
                )
            }
        }.getOrElse { emptyList() }
    }
}

/**
 * Turns the directory into candidates. Entries whose [PortalEntry.ssidHints] match the current SSID
 * rank ahead of hint-less entries; within that, higher confidence first. Ordering only — everything
 * is still emitted (SPEC §5.3).
 */
class PortalDirectory(private val entries: List<PortalEntry>) {

    fun candidatesFor(ssid: String?): List<Candidate> {
        val ssidLower = ssid?.lowercase()
        return entries
            .sortedWith(
                compareByDescending<PortalEntry> { e ->
                    ssidLower != null && e.ssidHints.any { it.lowercase() in ssidLower }
                }.thenByDescending { it.confidence },
            )
            .flatMap { e -> e.urls.map { Candidate(it, Candidate.Source.PORTAL_DIRECTORY) } }
    }

    companion object {
        fun fromJson(json: String) = PortalDirectory(PortalEntry.parseAll(json))
    }
}
