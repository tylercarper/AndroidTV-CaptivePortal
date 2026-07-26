package com.hotelwifi.webview

import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Functional tests for the D-pad interaction model of [PortalWebView] (SPEC §6, issue #4).
 * Instrumented because WebView needs a real Android context; run on the emulator via
 * connectedDebugAndroidTest. These pin the mode-toggle + key-routing contract without depending on
 * loading a real page.
 *
 * Views must be created and driven on the UI thread — [onUi] hops there.
 */
@RunWith(AndroidJUnit4::class)
class PortalWebViewTest {

    private fun <T> onUi(block: () -> T): T {
        var result: T? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    private fun newView() = PortalWebView(ApplicationProvider.getApplicationContext())

    private fun keyDown(code: Int) = KeyEvent(KeyEvent.ACTION_DOWN, code)

    @Test
    fun starts_in_focus_mode() {
        assertEquals(PortalWebView.Mode.FOCUS, onUi { newView().mode })
    }

    @Test
    fun menu_key_toggles_mode_and_notifies() {
        val seen = mutableListOf<PortalWebView.Mode>()
        val finalMode = onUi {
            val view = newView()
            view.onModeChanged = { seen.add(it) }

            assertTrue(view.onKeyDownDispatch(KeyEvent.KEYCODE_MENU, keyDown(KeyEvent.KEYCODE_MENU)))
            assertEquals(PortalWebView.Mode.CURSOR, view.mode)

            assertTrue(view.onKeyDownDispatch(KeyEvent.KEYCODE_MENU, keyDown(KeyEvent.KEYCODE_MENU)))
            view.mode
        }
        assertEquals(PortalWebView.Mode.FOCUS, finalMode)
        assertEquals(listOf(PortalWebView.Mode.CURSOR, PortalWebView.Mode.FOCUS), seen)
    }

    @Test
    fun focus_mode_does_not_consume_dpad() {
        // D-pad in focus mode must fall through to the WebView's own spatial navigation.
        val consumed = onUi {
            newView().onKeyDownDispatch(KeyEvent.KEYCODE_DPAD_DOWN, keyDown(KeyEvent.KEYCODE_DPAD_DOWN))
        }
        assertFalse(consumed)
    }

    @Test
    fun cursor_mode_consumes_dpad_and_center() {
        val allConsumed = onUi {
            val view = newView()
            view.setMode(PortalWebView.Mode.CURSOR)
            intArrayOf(
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_CENTER,
            ).all { code -> view.onKeyDownDispatch(code, keyDown(code)) }
        }
        assertTrue("cursor mode should consume all D-pad + center keys", allConsumed)
    }

    @Test
    fun isPortalKey_matches_dpad_and_toggle_keys() {
        assertTrue(isPortalKey(KeyEvent.KEYCODE_MENU))
        assertTrue(isPortalKey(KeyEvent.KEYCODE_DPAD_CENTER))
        assertFalse(isPortalKey(KeyEvent.KEYCODE_A))
        assertFalse(isPortalKey(KeyEvent.KEYCODE_VOLUME_UP))
    }
}
