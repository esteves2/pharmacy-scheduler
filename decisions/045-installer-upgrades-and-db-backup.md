# 045 — Installer upgrades in place; database backup on every launch

**Date:** 2026-12-20
**Approved by:** Martim ("sure" to the proposal: pin the installer version and upgrade ID before
the first install, and back up the database on every launch before Flyway runs).
**Council findings:** OPS-1, BE-3 (no backup), OPS-5 (installer can't upgrade).
**Files:** `pom.xml` (`installer.version`, `installer.upgrade-uuid`, jpackage args),
`backup/DatabaseBackup.java`, `PharmacySchedulerApplication.main`, `DatabaseBackupTest`.

## Installer

- `--win-upgrade-uuid` is pinned to `a870aecd-5e69-44b4-a0e1-dd47acc65e2b`. Windows uses it to
  recognise every future `.msi` as the same app and replace the installed copy. It must never
  change. Pinned now because the app is not yet installed at the pharmacy: the first install
  carries it.
- `--app-version` comes from the `installer.version` property (one place to bump). Windows only
  upgrades in place when the version is higher, so **every `.msi` that goes to the pharmacy needs
  a bump** (1.0.0 → 1.0.1 → …). A rebuilt `.msi` with the same version offers repair/remove.
- The data lives in `%APPDATA%\PharmaciaScheduler`, outside the install folder, so an upgrade or
  uninstall never touches it.

## Database backup

- `main()` snapshots `pharmacy.db` into `%APPDATA%\PharmaciaScheduler\backups\pharmacy-yyyyMMdd-HHmmss.db`
  before Spring starts, so the copy predates any Flyway migration a new version brings.
- The copy uses SQLite's `VACUUM INTO`, not a file copy: it produces a consistent snapshot even
  if another app instance has the database open, and it reads past a crashed transaction's
  journal correctly.
- First launch (no database yet): no backup. A backup failure prints to stderr and the app starts
  anyway; the schedule must stay usable.

## Assumptions not run by Martim

- **Retention:** keep every backup from the last 60 days, and always keep the newest 10 whatever
  their age. The council suggested "keep 30"; a count limit alone would let a day of repeated
  restarts push out the only copy from before a bad change, so the rule is by age with a count
  floor. The database is about 170 KB (Dec 2026), so 60 days of daily launches is around 10 MB.
- Backups run in development too (IntelliJ uses the same `%APPDATA%` database). Harmless and
  useful.
- Backups stay on the same disk. A copy to OneDrive or a USB drive would survive a disk failure;
  left for later.
- First release version stays 1.0.0, since nothing is installed yet.

## Verified (20 Dec 2026)

- Full build: 67 tests pass, including `DatabaseBackupTest` (5). The `.msi` contains the pinned
  upgrade code.
- Smoke test on Martim's real database via run-app.bat: the backup taken at launch holds schema
  V17 with Sara's period open-ended; the live database then migrated to V18 (end 2027-03-31).
  Both hold the same 1,491 shifts.
- Not yet verified: installing a higher-version `.msi` over an installed one in Windows Sandbox.
