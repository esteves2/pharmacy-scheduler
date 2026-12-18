# 038 — Weekends for reduced-hours workers: one in four, pair A, Thu–Fri off

**Date:** 2026-12-18
**Approved by:** Martim — "Sara's weekends: we go with what January says, as the rule for
reduced hours."
**Files:** `ShiftTemplates`, `ScheduleEngine` (`weekendPool`, `reducedHoursWeekendWorkers`,
`computeFolgaDays`), `WeekendAssigner` (`formPairs`, `wantsPairA`); tests in `ScheduleEngineTest`.

## What January shows (Sara, 30h)

Weeks 1–3: 9–15 Mon–Fri, weekend off. Week 4 (18–24 Jan): Mon 9–15, Tue 9–15, Wed 9–14,
Thu–Fri off, **Sat 8–15 + Sun 14–20**. Same in Oct, Nov and Dec: one weekend in four, always
Saturday morning + Sunday afternoon (pair A).

## Rule (applies to anyone on reduced hours who stays in the rotation, i.e. 20–39h)

1. **One weekend in four.** They're only a weekend candidate once 4 weeks have passed since their
   last worked Saturday. When due they're the longest-waiting, so the normal picker takes them.
2. **Always pair A** (Sat morning + Sun afternoon), never alternating. If they're a pharmacist,
   they anchor pair A and the other pharmacist goes to pair B — which also prevents the 28–29 Nov
   situation where two pharmacists shared pair A and pair B had none.
3. **Thursday–Friday are that week's folgas** (when neither is a holiday; otherwise the usual
   folga placement).
4. Their remaining hours go on Mon–Wed via the reduced-hours spread (decision 036): 30 − 13 =
   17 → 6, 6, 5. This reproduces Sara's January week exactly.

Constant: `ShiftTemplates.REDUCED_HOURS_WEEKEND_EVERY_WEEKS = 4`.

## Notes

- Holidays are unchanged: reduced workers ≥20h stay in the holiday rotation (Sara worked 8 Dec).
- With no history, a reduced-hours worker counts as due.
- If several reduced-hours workers are due the same weekend, they all want pair A; anyone who
  doesn't fit goes to pair B.
