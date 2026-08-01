# 030 — Cache-Control for the bundled SPA

**Date:** 2026-07-09
**Approved by:** Martim
**File:** `WebConfig.java` (new)

## Problem

After every frontend rebuild the browser kept showing the previous UI until a
manual hard-refresh / clear-site-data. Cause: Spring Boot served `index.html`
with a heuristically cacheable response, so the browser reused the old
`index.html`, which references the old content-hashed bundle — and that old
bundle is still on disk, so it loads with no error and the stale UI renders.

## Fix

`WebConfig` (a `WebMvcConfigurer`) overrides resource caching:

- `/assets/**` (the Vite content-hashed JS/CSS) → `max-age=365d, immutable`.
  Safe because a content change produces a new filename, never a stale hit.
- `index.html` and other root files (`*.html`, `logo.png`, `favicon.ico`) →
  `Cache-Control: no-cache`, i.e. the browser must revalidate with the server
  each load. On a rebuild the entry point changes (new hash reference), so the
  browser fetches it fresh and pulls the new bundle — no manual cache clear.

The `SpaController` forward (`forward:/index.html`) re-dispatches to the
`/index.html` resource handler, so the no-cache header applies to deep links too.

## Assumptions

- Assets are content-hashed by Vite (confirmed: `index-<hash>.js/.css`). If that
  ever changes, the immutable cache on `/assets/**` would need revisiting.
- `no-cache` means revalidate, not "never store" — the browser still does a
  conditional request and gets a 304 when unchanged, so the cost is one small
  round-trip, not a full re-download.

## Note

This is why the employee-cards change looked like it "didn't apply" — the code
shipped correctly; the browser was serving a cached `index.html`. One more
rebuild + restart activates this config, and the problem stops recurring.
