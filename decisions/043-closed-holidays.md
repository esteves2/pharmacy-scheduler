# 043 — Holidays can be closed days

**Date:** 2026-12-19
**Approved by:** Martim — "Christmas is a special day and everyone is off. We should be able to
edit the holidays in the tab we have for it, and let the user make a holiday either a reduced
schedule OR a fully closed day."
**Files:** `V17__holiday_closed.sql`, `PublicHoliday.closed`, `HolidayRequest/Response`,
`HolidayController`, `HolidayGeneratorService`, `DayType.CLOSED`, `ScheduleEngine`
(`closeDays`, `withClosedDayCredits`, generate/replan overloads with `closedDays`),
`ScheduleValidator`, `ScheduleService.closedDays`; Feriados page (edit form, mode choice), week
grid ("Farmácia fechada" row), month view and Disponibilidade labels; tests in
`ScheduleEngineTest` and `HolidayControllerTest`.

## Rule

- Each holiday has a mode: **open, reduced hours** (unchanged: Sunday template 08–20, reduced crew
  with a pharmacist, decision 024) or **closed** (nobody works).
- A closed day gets no shifts, skips the coverage checks, and is never a folga day (it is still
  a holiday for that).
- A closed weekday counts as a paid day for everyone: a fifth of their weekly target is credited
  when checking hours, so a Christmas week doesn't flag everyone as under 37h.
- A closed Saturday or Sunday removes that day's crew; the other weekend day is staffed as usual.
- Christmas (25 Dec) is closed: set by V17 for the years already stored and by the generator for
  future years. Everything else stays open until changed on the Feriados page.

## Assumptions not run by Martim

- "Reduced schedule" means the existing Sunday-hours crew; no per-holiday custom hours.
- Weekend workers whose weekend is partly closed still get both weekday folgas, so that week
  they may show under target. Rare (Christmas on a weekend); left as is.
- Only 25 Dec is closed by default. The Excel also showed Easter Sunday mornings only and 1 Jan
  opening at 9; those stay "open, reduced hours" unless changed on the Feriados page.
