# HotelWifi — Roadmap

The durable backlog. Each item is a **feature-sized, what-not-how** unit a future session can pick up
independently; each links to its section in [`SPEC.md`](./SPEC.md). These are mirrored as GitHub issues
(this file is the source if the issue tracker and repo ever drift).

Order below is rough priority. The two highest-risk items (**#2 discovery engine**, **#3 D-pad WebView**)
should be prototyped early — they are the project's real unknowns.

---

### 1. Scaffold the Android TV app skeleton
Stand up the Gradle/Compose-for-TV module so everything else has a home. minSdk 30; manifest with a
`LEANBACK_LAUNCHER` entry (primary), the captive-portal intent-filter using the **literal string**
`android.net.conn.CAPTIVE_PORTAL` + `category DEFAULT` (bonus), a TV banner, and
`usesCleartextTraffic="true"`. Toolchain per SPEC §8 (AGP 9.3, no `kotlin.android` plugin). Adds the
Gradle wrapper so `scripts/check-build-deps.sh` and CI light up.
→ SPEC [§3](./SPEC.md#3-platform-constraints-load-bearing-source-verified), [§8](./SPEC.md#8-toolchain-the-apps-target--not-necessarily-what-a-given-machine-has)

### 2. Portal discovery engine — candidate generation + parallel probing  *(centerpiece, high-risk)*
The core of the app. A candidate generator that fans out many portal-URL guesses (intent extra,
`generate_204` redirect, gateway IP, pattern expansion incl. Meraki-style hosts, bare IPs, seed
`portals.json` + remembered hits) and a parallel prober that tries them over the bound network with
redirects disabled and scores the responses. Explicitly **not** RFC 8908 (unavailable to us).
→ SPEC [§5](./SPEC.md#5-discovery-engine--the-centerpiece)

### 3. D-pad-drivable in-app browser  *(highest-risk — prototype first)*
The WebView the user actually signs in through, made drivable by remote: native focus mode (spatial nav
+ JS-injected high-contrast focus outlines / `scrollIntoView`) and a virtual-cursor fallback that
dispatches real touch events for hostile layouts. Injected JS manages focus/styling only.
→ SPEC [§6](./SPEC.md#6-remote-input--d-pad-drivable-webview-highest-risk-unknown)

### 4. `portals.json` dataset + manual URL entry
The seed dataset (known chain-branded domains + pattern templates) with a `confidence`/`lastVerified`
schema that ranks probe order but never gates, plus a manual-entry box always available from the
launcher. Directory browsing UI.
→ SPEC [§5.3](./SPEC.md#53-portalsjson--seed--ranking-data-not-a-gate)

### 5. Self-collection loop — learn the map
On a successful sign-in, record the winning URL keyed by SSID/BSSID (+ optional tagged hotel/location)
so the next visit tries it first. This is what makes "the mapping is collectible" real.
→ SPEC [§5.4](./SPEC.md#54-self-collection-loop-why-the-dataset-gets-better)

### 6. Companion scraper — grow the dataset without travelling
A standalone script that aggregates chain portal domains into `portals.json` so the seed set improves
between trips (complements the in-app self-collection loop).
→ SPEC [§5.3](./SPEC.md#53-portalsjson--seed--ranking-data-not-a-gate)

### 7. Report sign-in success back to Android
Detect completion (portal success redirect, or a fresh `generate_204` now returns 204), call
`CaptivePortal.reportCaptivePortalDismissed()`, then `bindProcessToNetwork(null)`. Handle both the
launched-via-intent path (we hold the `CaptivePortal` object) and the launcher path (unbind only).
→ SPEC [§7](./SPEC.md#7-reporting-success-back-to-android)

### 8. Signed release APK via tagged GitHub Releases
CI workflow that builds and signs a release APK on tag push and attaches it to a GitHub Release; needs a
keystore secret the user creates. Document `adb install` as the primary on-device path.
→ SPEC [§2](./SPEC.md#2-audience--distribution)
