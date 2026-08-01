# 031 — Bundle a complete runtime in the installer (fix clean-machine crash)

**Date:** 2026-08-01
**Approved by:** Martim
**File:** `pom.xml` (prod profile, jpackage arguments)

## Problem

Installing the `.msi` on a fresh PC crashed instantly — no window, no error.
That symptom is a JVM that dies before startup, i.e. a packaging fault, not app
logic or the database (a DB/migration fault would launch first, then error).

## Cause

jpackage was given the Spring Boot fat jar with no `--runtime-image` and no
`--add-modules`. For a non-modular fat jar, jpackage jlinks a trimmed runtime
from what `jdeps` can see — and `jdeps` cannot see inside the fat jar's nested
libraries. So the bundled runtime omitted modules the app needs at startup:
`java.sql` (SQLite/JDBC) and `java.desktop` (the `java.awt.Desktop` browser
launch). On the dev machine this never showed because IntelliJ runs against a
full JDK. On a clean machine, only the trimmed runtime exists → instant crash.

## Fix

Added to the jpackage arguments:

```
--runtime-image ${java.home}
```

`${java.home}` is the JDK running the build (it must be a JDK — jpackage itself
lives there), so it contains every module. jpackage now bundles that complete
runtime instead of a trimmed one, guaranteeing `java.sql`, `java.desktop`, and
anything else Spring loads reflectively are present.

## Trade-off / notes

- The installer grows (a full JDK vs a trimmed image). Correctness over size;
  this is a desktop app, not a download-size-sensitive one.
- A size-conscious alternative is `--add-modules ALL-MODULE-PATH` with a jlink
  step, but `--runtime-image` off the JDK is simpler and equally safe.
- Not yet verified end-to-end from here (can't build/run the msi in this env).
  Confirm by rebuilding `-Pprod` and installing on a clean machine (or after
  removing `%APPDATA%\PharmaciaScheduler`). If it still crashes, capture the real
  error with `java -jar target\jpackage-input\app.jar`.
