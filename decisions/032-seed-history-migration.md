# 032 — Seed real schedule history (V12)

**Date:** 2026-08-01
**Approved by:** Martim (scope + férias choices via prompt)
**File:** `src/main/resources/db/migration/V12__seed_history.sql` (generated)

## Why

The pharmacy asked for the previous months pre-loaded so the app opens with real
history and the engine has a rotation/hours record to schedule from on day one.

## Source & scope

Generated from the manual schedule `horarios junho - julho - 26.xlsx`. All 13
weekly blocks it contains — **ISO weeks 23–35, 1 Jun to 30 Aug 2026** — are seeded
as `schedule_week` (status PUBLISHED) plus their `shift_assignment` rows. Martim
chose to include the August weeks (planned, past-dated) too, not just Jun–Jul.

Counts: 13 weeks, 509 shift rows, 13 FERIAS absence ranges.

## Mapping decisions

- **Column→employee is per-week**: each block's header names who sits in each
  column, re-read per block (the roster rotates weekly).
- **Augusta & Mauricio excluded** — they appear every week but are the cleaner and
  driver, not in the `employee` table. Their columns are skipped.
- **Two-segment cells = shift with lunch break**: `10-14 15-19` → 10:00–19:00,
  break 14:00–15:00. Single-segment = straight shift, no break.
- **folga / feriado = no shift** (no row). **férias → FERIAS absence**, contiguous
  days merged into ranges, so holiday-days-used counts correctly.
- **`FEIRA` = off-counter work day** (a real thing, not a typo): Crisanta
  2026-06-26. The schema has no type for "working but not at the counter," so this
  one-off is left unlogged — no counter shift (no hours known) and *not* férias.
  Her férias is split around it (22–25 and 27–28). If a non-counter-work type is
  added later, this day should become that. Martim declined building it now.
- Employee ids 1–10 line up with `V2__seed_employees` insert order (Paula…Paulina).

## Safety / idempotency

Rows use `INSERT OR IGNORE`. On a fresh install nothing is ignored (identical
result). On Martim's existing dev DB — which may already hold 2026 test weeks —
it won't crash startup on a duplicate `schedule_week` (iso_year, iso_week) or
`shift_assignment` (week, employee, date); it skips what's already there.

## Verification

Applied the whole chain V1→V12 to a throwaway SQLite DB: all migrations succeed,
FK integrity clean, no orphan/again null week refs, every one of the 91 worked
days has ≥1 pharmacist on shift, and no employee's férias exceed the 22-day
allowance (Natty highest, 22). Re-running V12 leaves counts unchanged (13 / 509).

Not run through Flyway itself or the live app here — do that on a clean DB when
testing the installer.
