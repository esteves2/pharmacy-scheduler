# 034 — "Formação" (TRAINING) absence type

**Date:** 2026-12-18
**Approved by:** Martim — "if these are training days they should not subtract from a worker's
holiday allowance, so add that reason into the code and the UI and let the user insert it when
needed — this is a long-term use program."
**Files:** `model/AbsenceType.java`, `frontend/src/api/types.ts`, `AbsenceModal.tsx`,
`AvailabilityPage.tsx`, `WeekView.tsx`, `EmployeesPage.tsx`, migration `V14__seed_training_days.sql`

## Change

New absence type `TRAINING`, shown everywhere as **Formação** (indigo). It can be picked in the
absence dialog like any other type.

- **Vacation balance:** not affected — only `FERIAS` is counted against the 22 days.
- **Availability:** like every absence, the person isn't scheduled on those days.
- **Hours check:** credited at 8h/day like every non-FOLGA absence, so a training week doesn't
  flag UNDERTIME. Training is work time. *(My call — say if a training day should count as less.)*

## Seed data

V13 had dropped the four training-related cells as plain days off. V14 inserts them as TRAINING
with the original wording kept in the note:

| Who      | Dates            | Excel cell            |
|----------|------------------|-----------------------|
| Paula    | 2026-09-18       | folga em falta form   |
| Paula    | 2026-09-23       | folga em falta form   |
| Carolina | 2026-11-26 → 27  | folga formaç          |

*Assumption:* the Excel wording suggests these may be days off given **in return for** training
done on another day, rather than the training itself. Both are recorded as TRAINING because the
app has no "compensation day" type; the note preserves the distinction. If the pharmacy needs to
tell them apart (e.g. a compensation day shouldn't be credited as hours), that's a follow-up.

V13 was not edited: it is committed and may already be applied, and Flyway refuses to start if
an applied migration changes.
