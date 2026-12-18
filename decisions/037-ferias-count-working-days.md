# 037 — Férias count working days, not calendar days (supersedes 022)

**Date:** 2026-12-18
**Approved by:** not yet — found while testing decision 035. Grounded in the law; review.
**File:** `api/EmployeeController.java` (`computeHolidaysUsed`), test in `EmployeeControllerTest`

## Problem

Decision 022 counted every calendar day of a férias period against the 22-day allowance. With
the real Jun 2026 – Feb 2027 data loaded, that put most staff deep in the negative for 2026
(Natty "used" 38 days, Jéssica 32, Paula 24) — a Mon–Sun vacation week cost 7 days.

## The rule

Código do Trabalho, art. 238: the annual vacation is **22 dias úteis**, and for this purpose
working days are **Monday to Friday, excluding public holidays**. Weekends and holidays inside a
vacation period are not deducted.

## Change

`computeHolidaysUsed` counts only Mon–Fri days that aren't in `public_holiday`. It first makes sure
that year's holidays exist (`HolidayGeneratorService.ensureGenerated`), so the count is right for
years beyond the seeded 2026–2027.

2026 used, before → after (from the seeded data): Paula 24→16, Nídia 28→20, Jéssica 32→22,
Andreia 26→20, Natty 38→28, Carolina 25→17, Crisanta 25→17, Paulina 23→16.

## Not handled

- Art. 238 n.º 3: when someone's rest days fall on weekdays (weekend workers with weekday folgas),
  their non-holiday Saturdays/Sundays count instead. The app uses the plain Mon–Fri rule. For a
  rotating pharmacy rota this can be off by a day here and there; the manual balance (035) covers it.
- Natty is still above 22 working days for 2026. Either she had carry-over or extra days agreed —
  the manual balance is the place to record that.
- Data before June 2026 isn't in the app, so 2026 totals are incomplete regardless.
