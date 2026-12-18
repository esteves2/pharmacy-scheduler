# 039 — Midday layout by headcount: lunch breaks only on short days

**Date:** 2026-12-18
**Approved by:** Martim (the rule) — "if everyone is around we can make it so people don't take
lunch breaks, and if not enough people work then we can introduce them when we need."
The shift times per headcount are mine, read from the data; not separately approved.
**Supersedes:** the slot order of decision 018 (break shifts as overflow slots 6/7).
**Files:** `ShiftTemplates` (`middayLayout`, `EXTRA_MIDDAY_SHIFTS`, `REDUCED_HOURS_START`,
`middaySlotFor`), `WeekdayFiller`, `ScheduleEngine.seedSlotOwners`; tests in
`WeekdayFillerLayoutTest`, `ScheduleEngineTest.middayBreaks_onlyOnShortDays`.

## What the data says (Mar 2026 – Feb 2027, normal weekdays)

| People working | Days | Days with a break shift |
|---|---|---|
| 6 | 88 | 87 |
| 7+ | 127 | 10 (9 of them Mar–May) |

With 6 in: 8–16 ×2, 14–22 ×2, 10–19 (break 14–15), 9–18 (break 13–14).
With 7: 9–17, 10–18, 11–19 straight. With 8–9: the same plus 12–20.
With Sara (9–15) in and two other midday people: 10–18 and 11–19.

The engine did the reverse: slots 0–5 had no breaks, so a 6-person day got 9–17 and 10–18 and
left 18–19 with two people; the break shifts were overflow slots 6–7 used only on 7–8 person
days. Decision 018 read the March–June data as "7-person folga days use 10–19"; the larger
sample says that is the 6-person pattern.

## Rule

Full-length people in that day (not absent, not on reduced hours) minus the four anchors =
midday people `m`:

- `m = 1`: 10–19 break 14–15
- `m = 2`, nobody on reduced hours: 9–18 break 13–14, 10–19 break 14–15
- `m = 2`, someone on reduced hours in: 10–18, 11–19 (they cover 9–15)
- `m ≥ 3`: 9–17, 10–18, 11–19; anyone beyond gets 12–20, 9–17, 11–19, 10–18 in turn

The weekly cap of 2 lunch breaks per person (019) still applies: a third break shift becomes
11–19 or 9–17. Reduced-hours workers now always start at 09:00 (Sara's 9–15) instead of at
whatever slot they were picked into.

## Assumptions not run by Martim

- 5-person days (one midday person) use 10–19 with a break. One such day in the data.
- Midday slot ownership for the week now follows start time (09:00 / 10:00 / 11:00+), so a
  person keeps the same band while the exact shift changes with the day's headcount.
