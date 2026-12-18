# 033 — Seed real schedules Aug 2026 – Feb 2027 (V13)

**Date:** 2026-12-18
**Approved by:** Martim ("do it" — load the schedules Jéssica sent). Mapping details below are
my calls; review them.
**File:** `src/main/resources/db/migration/V13__seed_history_aug_feb.sql` (generated)

## Source

`horarios agosto 26 - janeiro 27.xlsx`, sent by Jéssica Dias on 9 Dec 2026. 27 weekly blocks,
Mon 3 Aug 2026 → Sun 7 Feb 2027 (ISO 2026-W32 … 2027-W05; 2026 has a W53). Same layout as the
earlier Excel; column→employee is re-read per block. Augusta and Mauricio skipped.

Result: 27 weeks, 1142 shifts, 29 férias ranges, 4 birthdays. Applied V1→V13 to a throwaway
SQLite DB: no orphans, FK clean, nobody over 40h.

## Decisions

1. **New migration, not an edit to V12.** V12 is already applied on Martim's dev DB; changing it
   breaks Flyway's checksum and the app won't start.
2. **V13 replaces the range instead of merging.** It deletes all `schedule_week`/`shift_assignment`
   rows for 2026-W32…2027-W05 and the seed-created absences (notes `Férias`, `Férias (saldo 2026)`,
   `Aniversário`) starting on/after 2026-08-03, then inserts. This replaces V12's *planned* August
   with the *real* one (6 cells differed). On a dev DB it also wipes any test weeks in that range.
3. **Status:** 2026 weeks PUBLISHED; 2027 weeks DRAFT, because Jéssica says January isn't
   published yet (pending Marta's approval of her own schedule).
4. **Sara's maternity ends 2026-10-04.** V4 ran it to 31 Dec; she's back on 5 Oct (30h
   breastfeeding schedule).
5. **Cell mapping:**
   - Shifts may use half hours (`9-13:30`, `13:30 - 20`). Two segments = shift with a break.
   - `10-19` and `9-18` with no break written → stored with the template breaks (14–15, 13–14),
     i.e. 8h worked, matching slots 6/7. *Assumption* — 3 cells.
   - `folga`, `feriado`, `Natal`, `0`, `folga em falta form`, `folga formaç` → no row (day off).
     **Superseded by decision 034:** the training-related cells are now recorded as TRAINING
     absences by V14.
   - `férias` → FERIAS absence. `férias 26` (Jéssica, 18–19 Jan 2027) → FERIAS with note
     `Férias (saldo 2026)`. **The app counts it against 2027**, not 2026 — it has no carry-over.
   - `ANIVERSÁRIO`, `B-DAY`, `Bday` → BIRTHDAY absence.

## What the data shows the app doesn't model yet

- **Sara:** fixed 30h pattern — 9–15 Mon–Fri for 3 weeks, then a 4th week of Wed 9–14, Thu–Fri off,
  Sat 8–15 + Sun 14–20. The validator will flag her UNDERTIME (<37h) every week.
- **Jéssica:** from January, fixed 10–18 Mon–Fri, no weekends, unless covering vacations (the week
  of 25 Jan she does 14–22).
- **A 12–20 shift** used 32 times by seven people — not an engine template.
- **Special opening hours:** Dec 24 and 31 close at 19:00; Jan 1 opens at 9:00. The app assumes
  standard hours, so those days show "no pharmacist" errors after 19:00 / before 9:00.
- **Real F-coverage gaps in the manual schedules:** both pharmacists in the same weekend pair on
  28–29 Nov (and 25–26 Jul, from V12), no F after 14:00 on 10 Jun, no F 8–9 on 17 Jul. Kept as-is;
  the app will show ERRORs on those historical weeks.
