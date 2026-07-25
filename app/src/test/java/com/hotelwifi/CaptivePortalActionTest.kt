package com.hotelwifi

import android.net.ConnectivityManager
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Guards the load-bearing fact from SPEC §3: the captive-portal action's *string value* is
 * "android.net.conn.CAPTIVE_PORTAL", which is what the manifest intent-filter must use. If a future
 * change ever hardcodes the constant's *name* instead, the intent-filter becomes a silent no-op.
 */
class CaptivePortalActionTest {

    @Test
    fun action_string_matches_manifest_filter() {
        assertEquals(
            "android.net.conn.CAPTIVE_PORTAL",
            ConnectivityManager.ACTION_CAPTIVE_PORTAL_SIGN_IN,
        )
    }
}
