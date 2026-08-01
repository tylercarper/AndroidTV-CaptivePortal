package com.hotelwifi.discovery

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device tests for portals.json parsing (SPEC §5.3). Instrumented because org.json is only real
 * on a device (it's stubbed in JVM unit tests).
 */
@RunWith(AndroidJUnit4::class)
class PortalDirectoryParsingTest {

    @Test
    fun parses_entries_with_urls_and_hints() {
        val json = """
          [{"id":"marriott","label":"Marriott","ssidHints":["marriott","bonvoy"],
            "urls":["http://marriottwifi.com/"],"confidence":0.5,"lastVerified":"2026-07"}]
        """.trimIndent()
        val entries = PortalEntry.parseAll(json)
        assertEquals(1, entries.size)
        assertEquals("Marriott", entries[0].label)
        assertEquals(listOf("http://marriottwifi.com/"), entries[0].urls)
        assertTrue("bonvoy" in entries[0].ssidHints)
    }

    @Test
    fun bundled_portals_json_is_valid_and_nonempty() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val json = ctx.assets.open("portals.json").bufferedReader().use { it.readText() }
        val entries = PortalEntry.parseAll(json)
        assertTrue("bundled portals.json should have entries", entries.isNotEmpty())
        // Every entry must carry at least one URL to be useful as a candidate.
        assertTrue(entries.all { it.urls.isNotEmpty() })
    }

    @Test
    fun malformed_json_yields_empty_not_crash() {
        assertEquals(emptyList<PortalEntry>(), PortalEntry.parseAll("{not valid"))
    }
}
