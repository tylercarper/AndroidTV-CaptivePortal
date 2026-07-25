# HotelWifi — Product & Technical Spec

> Authoritative "what & why" for the project. A contributor (human or agent) should be able to pick
> any roadmap item from [ROADMAP.md](./ROADMAP.md) and know the intended behavior without re-deriving
> it. Platform facts here were source-verified against AOSP; where a claim is load-bearing it says so.

## 1. Problem

An Android TV device (Chromecast, Shield, Sony/TCL/Hisense built-in TV) connects to hotel Wi-Fi but
frequently **never surfaces the system "Sign in to network" prompt**. It sits on a network with no
internet and no obvious way to reach the sign-in page. When the prompt *does* appear, the built-in
`CaptivePortalLogin` flow is painful to drive with a D-pad remote: the portal page is designed for a
mouse/touchscreen, and typing a room number or last name with an on-screen keyboard is slow.

**HotelWifi** is a personal Android TV app that makes getting online in a hotel room fast:

1. Registers as a handler for the system captive-portal action, so it *can* be chosen when the prompt
   appears.
2. Works as an ordinary launcher app the user opens deliberately when the prompt never fires.
3. **Aggressively discovers the portal sign-in URL** by generating and probing many candidate URLs in
   parallel over the portal network, backed by a self-collected dataset that grows with use.
4. Opens the winning URL in an in-app **WebView that is genuinely drivable by a D-pad**, then reports
   success back to Android so the network is promoted to the active connection.

### Non-goals
- No phone/tablet UI. Android TV (leanback, D-pad) only.
- Not a general-purpose browser. The WebView exists to complete a captive-portal login, nothing more.
- Not a public/multi-user product with a curated, conservative portal database. This is a **personal**
  app; it errs toward *trying more things*, not toward caution.
- No dependency on system/privileged APIs. Everything must work for a normal, unprivileged, sideloaded
  APK.

## 2. Audience & distribution
- **Personal use.** The dataset and heuristics are tuned for one traveler, not a general population.
- Distribution: **signed release APK attached to a tagged GitHub Release**. Primary on-device install
  path is `adb install` (Android TV ships no browser to download an APK), documented in the release
  issue.

## 3. Platform constraints (load-bearing, source-verified)

These shape every feature. Do not re-derive; if you think one is wrong, verify against AOSP first.

| Constraint | Consequence |
|---|---|
| The captive-portal action's **string value is `"android.net.conn.CAPTIVE_PORTAL"`** (the value of `ConnectivityManager.ACTION_CAPTIVE_PORTAL_SIGN_IN`) — *not* the constant's name. | The manifest intent-filter must use the **literal string** + `category DEFAULT`. Using `...CAPTIVE_PORTAL_SIGN_IN` is a silent no-op. |
| AOSP fires it as an unrestricted implicit intent, but the app **cannot become the default handler**. | The user sees a two-app chooser (us + system `CaptivePortalLogin`). ⇒ The **`LEANBACK_LAUNCHER` entry is the primary path**; the portal intent-filter is a bonus. |
| `CaptivePortal.reportCaptivePortalDismissed()` and `ignoreNetwork()` are **public**. `useNetwork()`, `reevaluateNetwork()`, `setDelegateUid()` are `@SystemApi` (blocked). | We report success with `reportCaptivePortalDismissed()`; we never need the blocked ones. |
| `ConnectivityManager.bindProcessToNetwork(network)` has **no `@RequiresPermission`**. | A normal app may pin its traffic to the portal Wi-Fi. |
| The portal network **lacks `NET_CAPABILITY_INTERNET`**, so a default `NetworkRequest` never matches it. | The request must `removeCapability(NET_CAPABILITY_INTERNET)` **and** `removeCapability(NET_CAPABILITY_VALIDATED)`, then `addTransportType(TRANSPORT_WIFI)`. |
| WebView reads proxy/network state **once at init**. | **Bind before the WebView is constructed**, prime it with `loadData("", "text/html", null)`, *then* load the URL. Always call `bindProcessToNetwork(null)` on exit or the whole process is stranded off-network. |
| **RFC 8908** (`LinkProperties.getCaptivePortalApiUrl()` / `getCaptivePortalData()`) is `@SystemApi @hide` and returns `null` without system permissions. | **Do not build on RFC 8908.** The discovery engine (§5) is the substitute. |
| Portals speak plain **`http://`**; HTTPS yields a cert error, not a login page. | Manifest needs `android:usesCleartextTraffic="true"`. All probes and the initial WebView load are `http://`. |
| Required permissions are all install-time `normal`. | `INTERNET`, `ACCESS_NETWORK_STATE`, `CHANGE_NETWORK_STATE`. No runtime prompts. |

## 4. UX — three entry points, one flow

```
                 ┌─────────────────────────────────────────────┐
  System prompt  │  "Sign in to network" chooser               │
  fires ─────────▶  → user picks HotelWifi (vs CaptivePortalLogin)
                 └───────────────┬─────────────────────────────┘
                                 │ intent carries EXTRA_CAPTIVE_PORTAL_URL
  Prompt never    ┌──────────────▼──────────────┐
  fires ──────────▶  HotelWifi launcher (banner) │
                 │  [Detect] [Directory] [Manual]│
                 └──────────────┬────────────────┘
                                ▼
                     Discovery engine (§5)
                                ▼
                     D-pad WebView (§6)
                                ▼
             reportCaptivePortalDismissed() + unbind → online
```

- **Portal-intent handler.** When launched via the captive-portal chooser, the intent carries a
  `CaptivePortal` parcelable and (usually) `EXTRA_CAPTIVE_PORTAL_URL`. We short-circuit discovery when
  the URL is present, and we hold the `CaptivePortal` object to report success at the end.
- **Launcher app.** When opened deliberately, the home screen offers **Detect** (run the engine),
  **Directory** (browse/select a known portal), and **Manual** (type a URL). Detect is the default,
  focused control.
- **D-pad WebView.** The winning URL opens in the in-app browser (§6).

## 5. Discovery engine — the centerpiece

The core bet of this app: **the portal URL for a given property is discoverable, and the mapping is
collectible.** Rather than shipping a cautious, confidence-gated list, the engine **generates many
candidate URLs and probes them in parallel**, keeps whatever responds like a login page, and
**remembers the winner** so the personal dataset improves with every trip.

```mermaid
flowchart TD
    A[Network available / launched via portal intent] --> B[bindProcessToNetwork on portal Wi-Fi]
    B --> C[Candidate generator]
    C --> C1[intent EXTRA_CAPTIVE_PORTAL_URL]
    C --> C2[generate_204 probe → Location redirect]
    C --> C3[Gateway IP → http://gateway/]
    C --> C4[Pattern expansion:\n chainwifi.com, connect.edge.ihg.com,\n secure.guestinternet.com,\n Meraki n#.network-auth.com, ...]
    C --> C5[Bare-IP probes: 1.1.1.1, 10.0.0.1, ...]
    C --> C6[Seed portals.json + remembered per-SSID hits]
    C1 & C2 & C3 & C4 & C5 & C6 --> D[Ranked candidate queue]
    D --> E[Parallel HTTP probes over bound network,\n redirects disabled, short timeout]
    E --> F{Looks like a login page?\n non-204 / form / redirect to portal host}
    F -->|yes| G[Winner → D-pad WebView §6]
    F -->|no / 204| E
    G --> H[User signs in]
    H --> I[reportCaptivePortalDismissed + bindProcessToNetwork null]
    I --> J[Record winner keyed by SSID/BSSID/location →\n dataset grows]
```

### 5.1 Candidate generator (fan out, don't be shy)
Sources, roughly in the order they earn their rank:
1. **`intent.getStringExtra(ConnectivityManager.EXTRA_CAPTIVE_PORTAL_URL)`** — public; present only when
   launched via the portal intent. Highest confidence when available.
2. **`generate_204` probe** over the bound network with redirects disabled; read the `Location` header.
   Hardcode `http://connectivitycheck.gstatic.com/generate_204` (what AOSP uses on R+). The workhorse.
3. **Gateway IP** from `LinkProperties.getRoutes()` / `WifiManager.getDhcpInfo()` → `http://<gateway>/`.
4. **Pattern expansion** — this is where "the mapping is collectible" becomes real. Expand templates
   into concrete hosts: `<chain>wifi.com`, chain-specific hosts (`connect.edge.ihg.com`,
   `svc-freebird.hyatt.com`), the multi-tenant `secure.guestinternet.com`, and recognizable vendor
   patterns including Meraki `n<N>.network-auth.com`. We generate and try these directly.
5. **Bare-IP probes** — common gateway/portal IPs (`1.1.1.1`, `10.0.0.1`, `192.168.1.1`, …).
6. **Seed `portals.json` + remembered hits** — entries we shipped plus every winner we've recorded for
   this SSID/BSSID/location.

### 5.2 Parallel prober
- Fires candidates concurrently over the **bound** portal network, **redirects disabled**, short
  per-probe timeout (a hotel LAN is fast; a dead candidate should fail quick).
- **Scoring:** `HTTP 204` with empty body = internet-is-clear / dead end; a **3xx redirect to a
  different host**, an **HTML page with a form**, or any **non-204 200** = probable portal hit.
- First strong hit wins and is handed to the WebView; remaining probes are cancelled. If several hit,
  prefer the highest-ranked source.

### 5.3 `portals.json` — seed + ranking data, **not a gate**
- Schema (per entry): `id`, `label`, `match` (SSID/BSSID/gateway hints), `candidates` (URLs and/or
  templates), `confidence` (0–1), `lastVerified` (ISO date), `source`.
- **`confidence`/`lastVerified` affect probe *order only*.** Nothing is withheld because confidence is
  low — if nothing better wins, everything gets tried. A wrong guess costs one fast probe.
- Ships with known chain-branded portal domains (stable franchise requirements):
  `marriottwifi.com`, `hiltonwifi.com`, `connect.edge.ihg.com`, `svc-freebird.hyatt.com`,
  `secure.guestinternet.com`, plus pattern templates. These are **seeds to grow**, not the ceiling.

### 5.4 Self-collection loop (why the dataset gets better)
On a successful sign-in, record the winning URL keyed by **SSID + BSSID (+ optional coarse location /
hotel name the user tags)**. Next visit to that property tries the remembered winner first. Over time
this personal history becomes the single best predictor — the app *learns the map* one hotel at a time.
A companion scraper (roadmap) can also aggregate chain portal domains into `portals.json` between trips
so the seed set grows without travel.

## 6. Remote input — D-pad-drivable WebView (highest-risk unknown)

WebView rendering is a solved problem on TV (it's what AOSP's own `CaptivePortalLogin` uses). The hard
part is **focus**: a WebView is a single focus target to the TV focus engine, and the DOM's fields are
invisible to it. Two modes, both required:

- **(a) Native focus mode.** Rely on WebView spatial navigation for simple portals; inject JS that adds
  **high-contrast `:focus` outlines** and calls `scrollIntoView` so the user can see where focus is.
- **(b) Virtual-cursor mode (fallback).** A D-pad-steered on-screen pointer that dispatches **real touch
  events** into the WebView, for hostile layouts that strand native focus. (Technique reference:
  the open-source `tv-bro` browser — **reference only, no code copied**; it is GPLv3 and we keep this
  repo non-GPL. We write our own cursor/focus code.)

> **Hard rule:** synthetic *key* events dispatched from injected JS are untrusted and will **not**
> activate controls. Injected JS may only manage **focus and styling** and read layout. Actual input
> comes from the native layer (spatial nav or the virtual cursor's touch events).

## 7. Reporting success back to Android
When the login completes (heuristic: the portal redirects to a success page, or a fresh `generate_204`
now returns 204), call **`CaptivePortal.reportCaptivePortalDismissed()`** on the object handed to us by
the intent, then `bindProcessToNetwork(null)`. If we were *not* launched via the intent (no
`CaptivePortal` object), we can only unbind and let Android's own validation re-evaluate the network.

## 8. Toolchain (the app's target — not necessarily what a given machine has)
- **AGP 9.3.0** → **Gradle 9.5.0**, **JDK 17+**, build-tools 36.0.0+, `compileSdk 36` (37 available).
- **AGP 9 has built-in Kotlin — do NOT apply `org.jetbrains.kotlin.android` for the app module.**
  Kotlin 2.3.x. Version catalog + Kotlin DSL.
- **`androidx.tv:tv-material:1.1.0`** + Compose BOM 2026.06.01. Skip `tv-foundation` (use standard
  Compose foundation). **Never mix TV Material with regular `androidx.compose.material3`.**
- **minSdk 30** (Android 11). targetSdk/compileSdk current.
- Newest Android TV emulator image is **API 36** (`system-images;android-36;android-tv;arm64-v8a`) —
  the TV testing ceiling; no API-37 TV image yet.
- Run `scripts/check-build-deps.sh` before building; see [CONTRIBUTING.md](../CONTRIBUTING.md).

## 9. Open questions / later
- Branch protection on `main` is not yet enforced (convention only; see workflow skill).
- Release signing needs a keystore secret the user must create (its own roadmap item).
- Success-detection heuristic (§7) may need tuning against real portals — expect iteration.
