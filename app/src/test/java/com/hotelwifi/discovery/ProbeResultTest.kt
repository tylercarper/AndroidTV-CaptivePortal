package com.hotelwifi.discovery

import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests for the scoring rules (SPEC §5.2). Pure — no I/O. */
class ProbeResultTest {

    private val c = Candidate("http://1.1.1.1/", Candidate.Source.BARE_IP)

    @Test
    fun status_204_is_clear() {
        val r = ProbeResult.score(c, 204, null, null)
        assertEquals(ProbeResult.Verdict.CLEAR, r.verdict)
        assertEquals(null, r.portalUrl)
    }

    @Test
    fun redirect_to_other_host_is_portal_with_target() {
        val r = ProbeResult.score(c, 302, "http://portal.hotel.example/login", null)
        assertEquals(ProbeResult.Verdict.PORTAL, r.verdict)
        assertEquals("http://portal.hotel.example/login", r.portalUrl)
    }

    @Test
    fun relative_redirect_is_resolved() {
        val r = ProbeResult.score(
            Candidate("http://10.0.0.1/", Candidate.Source.GATEWAY),
            302, "/welcome/login.html", null,
        )
        assertEquals(ProbeResult.Verdict.PORTAL, r.verdict)
        assertEquals("http://10.0.0.1/welcome/login.html", r.portalUrl)
    }

    @Test
    fun html_with_form_is_portal() {
        val r = ProbeResult.score(c, 200, null, "<html><body><form><input type=\"password\"></form></body></html>")
        assertEquals(ProbeResult.Verdict.PORTAL, r.verdict)
        assertEquals(c.url, r.portalUrl)
    }

    @Test
    fun plain_200_without_login_markers_is_no_portal() {
        val r = ProbeResult.score(c, 200, null, "<html><body><h1>Hello</h1></body></html>")
        assertEquals(ProbeResult.Verdict.NO_PORTAL, r.verdict)
    }

    @Test
    fun transport_error_is_unreachable() {
        val r = ProbeResult.score(c, null, null, null, transportError = "timeout")
        assertEquals(ProbeResult.Verdict.UNREACHABLE, r.verdict)
    }
}
