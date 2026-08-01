# 028 — Launch in a chromeless app window instead of the default browser

**Date:** 2026-07-09
**Approved by:** Martim (goal: "hide the browser chrome")
**File:** `PharmacySchedulerApplication.java` (`openBrowser`, `launchAppWindow`)

## Goal

The packaged app served its UI at `localhost:8080` and opened it via
`Desktop.browse`, i.e. the user's default browser with a full address bar and
tabs. Martim wanted it to stop reading as a browser tab. Nothing else about the
launch was wrong.

## Decision

On startup (packaged mode only), launch a Chromium browser with
`--app=http://localhost:8080`. That flag gives a dedicated window with no tabs,
no address bar, and no browser toolbar — the app in its own frame — for one
`ProcessBuilder` call and no new dependency.

Chosen over the heavier options discussed: JavaFX WebView (a second, older
rendering engine to debug against the Tailwind/React UI) and JCEF (bundles
Chromium, ~100MB+ on top of the 117MB installer). Both solve a problem we don't
have — the target is Windows, where Edge is always present.

## Details / assumptions

- **Browser order:** Edge first (ships with Windows 10/11, so effectively always
  present on the pharmacy PC), then Chrome. First executable found wins.
- **Resolution:** checks known absolute install paths for `msedge.exe` /
  `chrome.exe` (Program Files, Program Files (x86), and `%LOCALAPPDATA%` for
  Chrome's per-user install). The registry `App Paths` key would be more
  thorough but adds a `reg query` subprocess for a case these paths already cover.
- **Fallback:** if none is found, keep the old `Desktop.browse` (full browser).
  Better a normal browser than no UI.
- **No isolated `--user-data-dir`:** the app window reuses the default browser
  profile. Simpler, and if Edge is already open `--app` just spawns another
  window in the running process. Revisit only if profile-lock conflicts show up.
- **Dev unaffected:** `openBrowser` still no-ops unless `app.packaged` is set, so
  `mvn spring-boot:run` never spawns a window.

## Testing

Not compiled/run here (sandbox can't run the packaged app). To test: run with
`-Dapp.packaged=true` (or build the .msi via the prod profile) and confirm a
frameless Edge window opens on `localhost:8080`. If Edge/Chrome are absent, the
default browser should still open.
