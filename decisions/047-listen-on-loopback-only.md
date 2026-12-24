# 047 — The server listens on this PC only

**Date:** 2026-12-24
**Approved by:** Martim ("do it", must-list item 2 of the council's second session).
**Council findings:** OPS-4 (round 1), ops and backend (session 2).
**Files:** `application.properties` (`server.address=127.0.0.1`),
`PharmacySchedulerApplication.openBrowser`, `README.md`, `LoopbackOnlyTest`.

## Rule

- `server.address=127.0.0.1`: the app answers only on the PC it runs on. It has no login, so on
  all interfaces anyone on the pharmacy network or Wi-Fi could read and change the schedule.
  Windows also shows no firewall prompt on first launch, since nothing listens on the network.
- The app window opens `http://127.0.0.1:8080` instead of `localhost`: Windows can resolve
  `localhost` to the IPv6 address `::1` first, where nothing listens now.

## Assumptions not run by Martim

- Nobody needs the schedule from a second PC at the pharmacy. If that changes, it needs a login
  first, not just a wider address.
- `LoopbackOnlyTest` checks a refused connection on the machine's own network address; on a
  machine with no network address it skips that half.

## Verified (24 Dec 2026)

- Full build: 73 tests pass, including both `LoopbackOnlyTest` cases (the refusal half ran: the
  build PC has a network address).
- Clean install in Windows Sandbox with `test-install-auto.wsb` (Documents\Claude\Projects\
  Pharmacy Scheduler; results in `sandbox-results\`): silent install exit 0; first launch
  answers after ~20 s, `netstat` shows `127.0.0.1:8080` LISTENING only; the database is created
  with the 10 seeded staff; backup SKIPPED on first launch (no database yet); second launch makes
  `pharmacy-20261224-175432.db` and `last-backup.txt` reads OK.
