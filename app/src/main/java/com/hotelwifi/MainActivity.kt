package com.hotelwifi

import android.net.ConnectivityManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val launchedFromPortal =
            intent?.action == ConnectivityManager.ACTION_CAPTIVE_PORTAL_SIGN_IN
        val portalUrlFromIntent =
            intent?.getStringExtra(ConnectivityManager.EXTRA_CAPTIVE_PORTAL_URL)

        setContent {
            HotelWifiTheme {
                HomeScreen(
                    launchedFromPortal = launchedFromPortal,
                    portalUrlFromIntent = portalUrlFromIntent,
                )
            }
        }
    }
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

        // The three entry points from SPEC §4. Wiring is deferred to the feature issues;
        // Detect is the default focused control.
        Row3(
            first = { Button(onClick = { /* TODO(#3): run discovery engine */ }) { Text("Detect") } },
            second = { Button(onClick = { /* TODO(#5): browse portals.json directory */ }) { Text("Directory") } },
            third = { Button(onClick = { /* TODO(#5): manual URL entry */ }) { Text("Manual") } },
        )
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
