# 036 — Reduced working hours

**Date:** 2026-12-18
**Approved by:** Martim — "add a reduced working hours option that lets the user set the weekly
hours of a given worker or more … the algorithm adjusted for everyone being available and then
make sure it can handle people being out or on reduced working hours." Rules below are my calls,
grounded in Sara's real schedule; review them.
**Files:** migration `V15`, `model/WorkingHours`, `WorkingHoursRepository`, `EmployeeController`,
`ScheduleService`, `ScheduleEngine`, `WeekdayFiller`, `ShiftTrimmer`, `ScheduleValidator`,
`ShiftTemplates`, `EmployeesPage.tsx`, `WeekView.tsx`; tests in `ScheduleEngineTest`,
`EmployeeControllerTest`, `ScheduleServiceReducedHoursTest`.

## Model

A **working-hours period** per employee: start date, optional end date, weekly hours (4–40),
note. Any number of people can have one at the same time; periods for the same person may not
overlap. Outside a period everyone works the standard 40h. Seeded: Sara, 30h from 2026-10-05,
open-ended ("Horário de amamentação").

The engine stays a pure function: the service passes it a map employee → weekly hours for the
week. **With no periods the engine behaves exactly as before** — all existing tests unchanged.

## Rules

1. **Hours per day.** After weekend and holiday shifts are placed, what's left of the person's
   target is spread evenly over the weekdays they can work (not a holiday, not absent, not a
   folga), in whole hours, earlier days taking the remainder, max 8. 30h → 6h × 5; a 30h weekend
   week → 17h over 3 days → 6, 6, 5. This reproduces Sara's real schedule exactly.
2. **No anchors.** A reduced worker never takes the 08:00 opening or 22:00 closing slots — a
   shortened shift can't cover opening or closing. They take midday slots, cut to their hours,
   with no lunch break. If they're not needed in a slot they get their hours as a midday extra
   starting 09:00 (Sara's 9–15).
3. **Caps and floor are per person.** Overtime = above their own target; the trimmer trims to it;
   the undertime floor is target − 3 (the same margin as 37 vs 40).
4. **Absence credit** for the hours check is target ÷ 5 per day (8h for 40h, 6h for 30h).
5. **Weekend/holiday rotation.** Anyone at **20h/week or more** stays in the rotation; below 20h
   they're left out (a 13h weekend would be most of their week). Sara (30h) rotates.
6. **A period that touches a week applies to the whole week.** If someone goes from 30h to 40h on
   a Wednesday, that whole week is planned at 30h. If two periods touch the same week, the later
   one wins.

## Known differences from the pharmacy's arrangement

- Sara's agreement is weekends **1 in 4**, always Sat morning + Sun afternoon. The engine rotates
  her like everyone else (≈ every other weekend, alternating pairs). Hours still come out right
  (13 + 17 = 30), but the frequency and pair don't match the agreement. See "still missing".
- The legal 2h/day breastfeeding leave counts as time worked. The app treats her 30h as her full
  week (no undertime warnings), which matches that in practice.
