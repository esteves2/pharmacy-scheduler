# 046 — Backup hardening; an older version refuses a newer database

**Date:** 2026-12-20
**Approved by:** Martim ("go for it" to must-list item 1 of the council's second session:
temp-then-rename, a visible backup status, a restore procedure, refuse older versions).
**Council findings:** backend NEW-1/NEW-2, ops (downgrade allowed by jpackage; no restore
procedure), tests (no test that a failed backup never stops startup).
**Files:** `backup/DatabaseBackup.java`, `DatabaseBackupTest`, `OlderVersionRefusesNewerDatabaseTest`,
`application.properties`, `docs/RESTORE.md`, `README.md`.

## Rules

- **Temp then rename.** `VACUUM INTO` writes `pharmacy-<stamp>.db.tmp`; the file gets its final
  name only after the copy completes. A failed run (corrupt database, full disk) leaves no file
  that counts toward the 10 always kept, so repeated failures can't push out the last good copies.
  Leftover `.db.tmp` files from a crashed run are removed at the next backup.
- **Visible status.** Each start writes `backups\last-backup.txt` with `OK`, `SKIPPED` or
  `FAILED` and the reason. The installed app has no console and no log file yet (OPS-2), so this
  is where Martim looks first. A failure still never stops the app from starting.
- **Restore procedure** in `docs/RESTORE.md`, linked from the README.
- **Version guard.** `spring.flyway.ignore-migration-patterns=` (empty). jpackage's `.msi` allows
  downgrades, and Flyway's default `*:future` would start old code on a newer schema silently.
  Empty patterns make validation fail on a migration the code doesn't know, so the app refuses to
  start. Checked in Spring Boot's FlywayAutoConfiguration: the list passes to Flyway with no
  "not empty" condition. `OlderVersionRefusesNewerDatabaseTest` proves it end to end.

## Assumptions not run by Martim

- `last-backup.txt` holds only the latest run, not a history. The backup file names already show
  when each successful run happened.
- An older version refusing to start shows nothing on screen until a log file or startup error
  dialog exists (OPS-2, should-list). The restore doc says what to do.

## Verified (20 Dec 2026)

- Full build: 71 tests pass, including 8 in `DatabaseBackupTest` and
  `OlderVersionRefusesNewerDatabaseTest` (Flyway: "Detected applied migration not resolved
  locally: 999"). With Flyway's default `*:future` that test would fail, so it pins the setting.
- Smoke test on Martim's real database via run-app.bat: new backup `pharmacy-20261220-145354.db`,
  `last-backup.txt` reads `OK`, no `.tmp` left.
