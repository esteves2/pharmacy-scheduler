# 040 — Fixed weekday schedule (Jéssica 10–18 from January 2027)

**Date:** 2026-12-18
**Approved by:** Martim — "Jéssica's fixed 10–18, she is the one who makes schedules so I think
we can say it's approved."
**Files:** `V16__fixed_schedule.sql`, `FixedSchedule`, `FixedScheduleRepository`,
`engine/model/FixedShift`, `ScheduleEngine` (`withoutFixed`, `fixedOn`, `withFixedFallback`),
`WeekdayFiller`, `ScheduleService.fixedShifts`, `EmployeeController` (`/fixed-schedule`),
`EmployeeDetailDto.fixedShift`, Funcionários page ("Horário fixo" section, card badge); tests in
`ScheduleEngineTest`, `WeekdayFillerLayoutTest`, `EmployeeControllerTest`,
`ScheduleServiceFixedScheduleTest`.

## What the data says

March–December 2026: Jéssica worked every other weekend (every week she wasn't on férias
alternated), switching between pair A and B. In the weeks between she held one shift all week,
alternating 14–22 and 8–16. Martim: "when she does not work weekends she is on a fixed rotation",
and she covers a weekend when there is no other pharmacist.

January 2027: Jéssica works 10–18 Monday to Friday in four of five weeks (one with a holiday,
one with two days of férias), no weekends after 2–3 Jan. The exception is the week of 25 Jan:
Cristina was away part of the week and Jéssica closed 14–22 all five days.

## Rule

- A fixed-schedule period: start date, optional end date, start and end time (4–8h, inside
  08:00–22:00). Same shift Monday to Friday.
- The worker is left out of weekend and holiday crews while the period covers that date.
- **Weekend fill-in** (Martim, Dec 2026: "keep her off weekends, but she can fill into the
  rotation as needed" when the numbers don't allow it, e.g. Sara on maternity leave or someone
  off sick). The fixed workers join the weekend pool when, among the others in on both days and
  rested (didn't work last weekend), there are fewer than four people or fewer than two
  pharmacists. Having waited longest, they are then picked. They get the normal two weekday
  folgas and keep their fixed shift on the other weekdays. An INFO message says so.
  *My reading, not confirmed:* "the rotation as we want it" = nobody works two weekends in a
  row, which is what the 2026 data shows.
- On weekdays they get exactly their shift and take the midday slot closest to it; on a tie the
  one ending earlier goes, so the evening shoulder stays covered.
- If the week planned that way leaves any open hour without a pharmacist, the engine plans the
  week again with the fixed workers flexible on weekdays (still no weekends or holidays) and
  keeps that version when it has fewer uncovered hours. An INFO message says so.
- Seeded: Jéssica from 2027-01-04, open-ended.

## Assumptions not run by Martim

- **Whole week, not single days.** The release applies to the whole week, copying the 25 Jan
  week, rather than only to the day that lacks a pharmacist. Smaller hour swings per day would
  be the other option.
- **No holidays.** Fixed workers are never put on a holiday crew. One data point: Jéssica had
  the 15 Jan holiday off.
- A fixed schedule combined with reduced hours is not handled; the fixed shift wins on weekdays.
- **Capacity.** With Jéssica off weekends and Sara on one weekend in four, Paula, Nídia, Andreia
  and Cristina carry every weekend pharmacist slot: each works every other weekend, with no
  slack when one of them is away.
