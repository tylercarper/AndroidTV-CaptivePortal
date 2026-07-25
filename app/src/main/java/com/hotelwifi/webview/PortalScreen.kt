package com.hotelwifi.webview

import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

/**
 * Hosts [PortalWebView] and a small status line. The host activity forwards key events to the
 * [PortalWebView] via the callback captured in [onWebViewReady] so the mode toggle and cursor D-pad
 * work regardless of Compose focus.
 */
@Composable
fun PortalScreen(
    url: String,
    modifier: Modifier = Modifier,
    onWebViewReady: (PortalWebView) -> Unit = {},
) {
    var mode by remember { mutableStateOf(PortalWebView.Mode.FOCUS) }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PortalWebView(ctx).apply {
                    onModeChanged = { mode = it }
                    load(url)
                    onWebViewReady(this)
                }
            },
        )

        // Status line: current mode + hint. Kept minimal for the prototype.
        Text(
            text = "${if (mode == PortalWebView.Mode.CURSOR) "Cursor" else "Focus"} mode  •  " +
                "MENU to toggle" +
                if (mode == PortalWebView.Mode.CURSOR) "  •  D-pad moves cursor, OK taps" else "",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        )
    }
}

/** True if [keyCode] is one the portal browser wants to handle itself. */
fun isPortalKey(keyCode: Int): Boolean = when (keyCode) {
    KeyEvent.KEYCODE_MENU,
    KeyEvent.KEYCODE_BUTTON_Y,
    KeyEvent.KEYCODE_DPAD_LEFT,
    KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_UP,
    KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER,
    KeyEvent.KEYCODE_BUTTON_A,
    -> true
    else -> false
}
