package com.hotelwifi

import android.net.ConnectivityManager
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.lifecycle.lifecycleScope
import com.hotelwifi.discovery.DiscoveryController
import com.hotelwifi.discovery.DiscoveryOutcome
import com.hotelwifi.webview.PortalScreen
import com.hotelwifi.webview.PortalWebView
import com.hotelwifi.webview.isPortalKey
import kotlinx.coroutines.launch

/**
 * Single-activity entry point for both paths described in SPEC §4:
 *  - launched from the TV launcher (LEANBACK_LAUNCHER) — the primary path;
 *  - launched from the system "Sign in to network" chooser (ACTION_CAPTIVE_PORTAL) — the bonus path,
 *    in which case the intent carries a CaptivePortal object and (usually) EXTRA_CAPTIVE_PORTAL_URL.
 *
 * This skeleton only records which path we came in on; the discovery engine (§5), the D-pad WebView
 * (§6), and success reporting (§7) are separate roadmap items.
 */
class MainActivity : ComponentActivity() {

    // The active portal browser, when we're on the portal screen. The activity forwards key events
    // to it so the mode toggle + cursor D-pad work regardless of Compose focus.
    private var portalWebView: PortalWebView? = null

    // Which screen we're on. null = home; a URL = the portal browser. Drives both the UI and back.
    private var portalUrl by mutableStateOf<String?>(null)

    // Home-screen discovery status shown to the user while/after "Detect" runs.
    private var detectStatus by mutableStateOf<DetectStatus>(DetectStatus.Idle)

    private val discovery by lazy { DiscoveryController(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val launchedFromPortal =
            intent?.action == ConnectivityManager.ACTION_CAPTIVE_PORTAL_SIGN_IN
        val portalUrlFromIntent =
            intent?.getStringExtra(ConnectivityManager.EXTRA_CAPTIVE_PORTAL_URL)
        portalUrl = portalUrlFromIntent

        // Back handling via the AndroidX dispatcher (onBackPressed is deprecated / not called for
        // gesture back). In the portal browser, Back navigates the WebView, then returns home.
        onBackPressedDispatcher.addCallback(this) {
            val wv = portalWebView
            when {
                wv != null && wv.canGoBack() -> wv.goBack()
                portalUrl != null -> { portalWebView = null; portalUrl = null } // portal → home
                else -> {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed() // let the system handle it
                }
            }
        }

        setContent {
            HotelWifiTheme {
                // Home ↔ portal browser. "Detect" runs the discovery engine (§5); Manual opens the
                // browser directly. The directory (#5) will supply a picker later.
                val current = portalUrl
                if (current == null) {
                    HomeScreen(
                        launchedFromPortal = launchedFromPortal,
                        portalUrlFromIntent = portalUrlFromIntent,
                        detectStatus = detectStatus,
                        onDetect = { runDetect(portalUrlFromIntent) },
                        onOpenPortal = { portalUrl = it },
                    )
                } else {
                    PortalScreen(
                        url = current,
                        onWebViewReady = { portalWebView = it },
                    )
                }
            }
        }
    }

    /** Run the discovery engine and, on success, open the winning URL in the D-pad WebView (§6). */
    private fun runDetect(intentUrl: String?) {
        if (detectStatus is DetectStatus.Searching) return
        detectStatus = DetectStatus.Searching
        lifecycleScope.launch {
            when (val outcome = discovery.detect(intentUrl)) {
                is DiscoveryOutcome.Found -> {
                    detectStatus = DetectStatus.Idle
                    portalUrl = outcome.url // keeps the network bound for the WebView (SPEC §3)
                }
                is DiscoveryOutcome.NotFound -> {
                    discovery.release()
                    detectStatus = DetectStatus.NotFound(clear = outcome.clear)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        discovery.release() // never leave the process stranded off-network (SPEC §3)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val wv = portalWebView
        if (wv != null && isPortalKey(keyCode) && wv.onKeyDownDispatch(keyCode, event)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

/** Demo URL used by Manual until the directory / manual-entry UI (#5) lands. */
const val DEMO_PORTAL_URL = "https://example.com/"

/** Home-screen state for the "Detect" flow (SPEC §5). */
sealed interface DetectStatus {
    data object Idle : DetectStatus
    data object Searching : DetectStatus
    data class NotFound(val clear: Boolean) : DetectStatus
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HotelWifiTheme(content: @Composable () -> Unit) {
    // TV Material theme (SPEC §8: never mix with androidx.compose.material3).
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

@Composable
fun HomeScreen(
    launchedFromPortal: Boolean,
    portalUrlFromIntent: String?,
    modifier: Modifier = Modifier,
    detectStatus: DetectStatus = DetectStatus.Idle,
    onDetect: () -> Unit = {},
    onOpenPortal: (String) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(text = "HotelWifi", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (launchedFromPortal) {
                "Launched from the sign-in prompt" +
                    (portalUrlFromIntent?.let { "\nPortal URL: $it" } ?: "")
            } else {
                "Get online in a hotel room"
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(32.dp))

        // The three entry points from SPEC §4. Detect (default focus) runs the discovery engine (§5);
        // Manual opens the browser directly. Directory picker is #5.
        Row3(
            first = {
                Button(
                    onClick = onDetect,
                    enabled = detectStatus !is DetectStatus.Searching,
                ) {
                    Text(if (detectStatus is DetectStatus.Searching) "Searching…" else "Detect")
                }
            },
            second = { Button(onClick = { /* TODO(#5): browse portals.json directory */ }) { Text("Directory") } },
            third = { Button(onClick = { onOpenPortal(DEMO_PORTAL_URL) }) { Text("Manual") } },
        )

        // Discovery status line.
        val status = detectStatus
        if (status is DetectStatus.NotFound) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (status.clear) {
                    "No sign-in page found — this network may already be online."
                } else {
                    "No sign-in page found. Try Manual to enter the URL."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun Row3(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    third: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Row {
        first()
        Spacer(Modifier.width(16.dp))
        second()
        Spacer(Modifier.width(16.dp))
        third()
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun HomeScreenPreview() {
    HotelWifiTheme {
        HomeScreen(launchedFromPortal = false, portalUrlFromIntent = null)
    }
}
