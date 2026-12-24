# pharmacy-scheduler

Weekly staff scheduling for Farmácia Esperança (Santa Cruz, Madeira). Replaces the
manual Excel schedule. Runs as a local Windows desktop app: Spring Boot + SQLite
backend, React frontend, shipped as a self-contained `.msi` installer.

Full specification: [`docs/SPEC.md`](docs/SPEC.md). Design decisions: [`decisions/`](decisions/).

## What it does

- Generates a week's schedule from the staff list, absences and public holidays,
  enforcing a pharmacist on duty every open hour, 37–40h per person, ≤2 lunch-break
  shifts per week, and a fair weekend/holiday rotation.
- Lets the manager edit cells by hand, replan mid-week after a sick day, and publish.
- Tracks absences (férias, sick, folga, maternity, birthday) and the 22-day vacation
  balance per employee.

## Stack

Java 21 · Spring Boot 4 · SQLite + Flyway · Hibernate · React 18 + TypeScript + Vite + Tailwind.
The Maven build installs Node locally and builds the frontend into
`src/main/resources/static`, so one build produces one JAR.

## Run in development

Use the IntelliJ run configuration `PharmacySchedulerApplication`, or:

```
./mvnw spring-boot:run          # Git Bash
.\mvnw.cmd spring-boot:run      # PowerShell
```

Then open http://127.0.0.1:8080 (the server listens on this PC only). Frontend-only changes: `cd frontend && npm run build`,
then restart the app.

Tests: `./mvnw test`. `ScheduleEngineTest` holds the engine invariants — run it after
any engine change.

## Build the installer

Needs JDK 21 and WiX Toolset **v3.14.1** (not v4+) on the build machine.

```
./mvnw -Pprod clean verify      # Git Bash
.\mvnw.cmd -Pprod clean verify  # PowerShell
```

Output: `target/installer/Farmacia Scheduler-1.0.0.msi` (~134 MB). It bundles a
complete Java runtime, so the target PC needs nothing pre-installed. Install by
double-clicking and approving the Windows admin prompt. The installed app opens in a
chromeless Edge/Chrome window.

Test a clean install with Windows Sandbox before shipping.

## Data

The database lives at `%APPDATA%\PharmaciaScheduler\pharmacy.db`, for both dev runs and
the installed app. On a fresh machine Flyway creates it and runs every migration,
including `V12` and `V13`, which pre-load the real schedules from June 2026 to February 2027.
An existing database is kept on reinstall and is never re-seeded.

Every start copies the database to `%APPDATA%\PharmaciaScheduler\backups` first, and
`backups\last-backup.txt` records whether that worked. To restore one, see
[docs/RESTORE.md](docs/RESTORE.md).
