# HotelWifi (AndroidTV-CaptivePortal)

A personal **Android TV** app for defeating hotel-room captive portals. Android TV devices often connect
to hotel Wi-Fi but never show the "Sign in to network" prompt — and when they do, the portal page is
miserable to drive with a D-pad. HotelWifi:

- registers as a handler for the system captive-portal action (so it can be picked when the prompt fires),
- works as a normal launcher app when the prompt never fires,
- **aggressively discovers the sign-in URL** by generating and probing many candidates in parallel,
  learning a personal per-hotel map as you travel, and
- opens the portal in a **D-pad-drivable WebView**, then reports success back to Android.

## Where to start

- **[docs/SPEC.md](docs/SPEC.md)** — what & why, the verified platform constraints, and the discovery
  engine design (the centerpiece).
- **[docs/ROADMAP.md](docs/ROADMAP.md)** — the feature backlog (mirrored as GitHub issues).
- **[CONTRIBUTING.md](CONTRIBUTING.md)** — build preflight, toolchain, and workflow.

Status: **foundation** (spec + tooling + CI). The app module itself is roadmap issue #1.
