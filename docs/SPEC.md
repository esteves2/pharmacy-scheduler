# Pharmacy Scheduler — Specification

Current as of December 2026. Individual design decisions and their reasoning live in
`decisions/` (numbered 008–032 plus a few unnumbered records). Where this document and a
decision record disagree, the newer decision wins — update this file.

## Context

Farmácia Esperança, Santa Cruz, Madeira. The app replaces a manually maintained Excel
schedule. It runs locally on the pharmacy PC: Spring Boot on `localhost:8080`, SQLite on
disk, React UI in a chromeless browser window. No cloud, no login.

The real manual schedules (`horario analise.xlsx`, Mar–Jun 2026, and
`horarios junho - julho - 26.xlsx`, Jun–Aug 2026) are the ground truth for the rules
below. Where the client's stated rules and their own schedules disagreed, the schedules
won.

## Staff

| ID | Name     | Role | Note                         |
|----|----------|------|------------------------------|
| 1  | Paula    | F    |                              |
| 2  | Nidia    | F    |                              |
| 3  | Jéssica  | F    | Pharmacy manager             |
| 4  | Andreia  | F    |                              |
| 5  | Cristina | F    |                              |
| 6  | Sara     | F    | Back from maternity 5 Oct 2026 on a 30h breastfeeding schedule |
| 7  | Natty    | T    |                              |
| 8  | Carolina | T    |                              |
| 9  | Crisanta | T    |                              |
| 10 | Paulina  | T    |                              |

F = Farmacêutica, T = Técnica. IDs come from the insert order in `V2__seed_employees.sql`.

Augusta (cleaner) and Mauricio (driver) appear in the Excel for hour tracking only. They
are not counter staff and are excluded from scheduling and coverage.

There are no contract tiers. Everyone has a 40h baseline and everyone rotates weekends,
F and T alike (decision 021 removed the old `contract_hours` column).

Availability is modelled only through absences — there is no status column on employee.

## Opening hours

- Mon–Sat: 08:00–22:00
- Sunday and public holidays: 08:00–20:00. The pharmacy never closes.

## Hard rules

1. **A pharmacist (F) is present every open hour.** Legal requirement. Violations are
   validation ERRORs and block publishing.
2. **Weekday shifts are 8 hours** (break shifts are 9h on the premises, 8h worked).
3. **Hours: target 40h, floor 37h, ceiling 40h.** A weekend week nets 37h
   (13h weekend + 3 × 8h weekday) and `13 + 8n` can never land between 38 and 40, so the
   floor is 37h (decision 014). Overstaffing is acceptable — staff are salaried.
4. **At most 2 lunch-break shifts per person per week** (decision 019). 97% of real
   person-weeks respect this.
5. **Same window all week, not the identical shift.** A person keeps their time window;
   past the break budget they work the no-break variant of it (e.g. 10–19 with break →
   11–19 straight).

## Shift templates

### Weekday (Mon–Fri, not a holiday)

Every weekday has two 08–16 openers and two 14–22 closers (the F anchors). Everyone else
on a full-length day works the midday band, and its layout depends on how many of them are in
that day (decision 039). The real schedules only use lunch-break shifts when the day is short:
87 of 88 six-person days had them, 10 of 127 days with seven or more.

| Midday people | Shifts |
|---|---|
| 1 | 10–19 (break 14–15) |
| 2 | 09–18 (break 13–14), 10–19 (break 14–15) |
| 2, someone on reduced hours in | 10–18, 11–19 (the reduced worker covers 09–15) |
| 3 | 09–17, 10–18, 11–19 |
| more | extras in turn: 12–20, 09–17, 11–19, 10–18, capped at each person's target |

Break shifts keep a third person in for 18–19 on short days; with three or more midday people
the straight 11–19 does that. Reduced-hours workers always start at 09:00. A fixed-schedule
worker keeps their own shift and replaces the closest midday shift (decision 040). Only the
four anchors raise "could not fill" warnings; overstaffing extras make generation work at any
headcount (decisions 017, 020).

### Saturday

| Shift   | Time  | Hours |
|---------|-------|-------|
| Morning | 08–15 | 7h    |
| Evening | 15–22 | 7h    |

### Sunday and public holidays

| Shift   | Time  | Hours |
|---------|-------|-------|
| Morning | 08–14 | 6h    |
| Evening | 14–20 | 6h    |

### Weekend pairs

Four people work each weekend, in two pairs, each pair with at least one F:

- **Pair A:** Sat 08–15 + Sun 14–20 = 13h
- **Pair B:** Sat 15–22 + Sun 08–14 = 13h

A person alternates A ↔ B across the weekends they work (decision 023).

## Headcount

| Day type        | Hour    | Minimum | Target |
|-----------------|---------|---------|--------|
| Weekday         | 08–09   | 2       | 2      |
| Weekday         | 09–10   | 2       | 3      |
| Weekday         | 10–18   | 3       | 4      |
| Weekday         | 18–19   | 2       | 3      |
| Weekday         | 19–22   | 2       | 2      |
| Sat / Sun / Hol | all     | 2       | 2      |

No pharmacist present or headcount below minimum is an ERROR. Below target is INFO
(normal when someone is trimmed). Hours outside 37–40h are WARNINGs on the employee.

## Engine

```
ScheduleEngine            pure computation, no DB access
  ├── WeekendAssigner     weekend pairs and holiday crews
  ├── WeekdayFiller       weekday slots, F anchors, break budget, overstaffing extras
  ├── ShiftTrimmer        removes assignments to bring people back to ≤40h
  └── ScheduleValidator   coverage, headcount and hours checks

ScheduleService           loads history/absences/holidays, calls the engine, persists
```

`ScheduleEngine.generate()` and `replan()` take data in and return a `WeekResult`
(days, validation messages, hours per employee). Everything history-based is derived
by the service from `shift_assignment` rows — there are no stored counters.

### Weekend rotation (decision 023)

1. Filter out anyone absent.
2. Pick the 4 workers who have waited longest since their last weekend.
3. Enforce at least 2 F by swapping the most recent técnica for the longest-waiting
   pharmacist if needed.
4. Form pairs so each has an F, giving each person the opposite of their last pattern
   (last Saturday starting before 12:00 = Pair A).

Result: everyone works about 2 weekends a month, matching the real schedules.

### Folgas

Every weekend worker gets 2 consecutive weekday folgas, computed in memory (not stored as
absences), with at most 2 people off per day. A folga is never placed on a public
holiday (decision 024). Replan computes folgas too (decision 025).

### Public holidays (decision 024)

- Holidays use the Sunday template with a reduced crew of 4, at least 2 F.
- Holiday crews are picked from a separate scoreboard: each person's most recent shift
  on a holiday, 1-year lookback, independent of the weekend rotation.
- Holiday weeks run below 37h by design (6h days, folgas kept).

### Weekday fill

For each weekday, the layout above is filled in order: openers, the 09:00/10:00 midday
slots, closers, the 11:00 midday slot, then extras. Candidates are sorted by recent hours
(4-week lookback) and then this week's hours, so cross-week fairness is a tiebreaker,
not a constraint. A non-weekend pharmacist is preferred for the morning and evening F
anchors (decision 016) so coverage stays stable on weekend workers' folga days. Each
person's break count is tracked; past 2 they get the no-break version of their window.

### Trim and validate

The trimmer removes the safest assignment from anyone over 40h, never dropping below
minimum headcount or breaking F coverage. The validator then scans every open hour and
every employee. Absence days (except FOLGA) are credited at 8h before the undertime
check, so sick or maternity weeks don't flag.

### Replan

For mid-week changes such as a sick day:

1. Keep every assignment before today; regenerate from today forward.
2. Seed hours and the weekly break counter from the kept days (decision 025).
3. If Saturday is past and Sunday isn't, keep Saturday and regenerate Sunday alone.
4. Re-validate the whole week and save it as DRAFT for review.

## Absences

| Type      | Meaning                                |
|-----------|----------------------------------------|
| FERIAS    | Vacation; counts against the 22-day balance in working days — Mon–Fri, excluding public holidays (art. 238 CT, decision 037) |
| SICK      | Sick leave; usually followed by a replan |
| FOLGA     | Day off                                 |
| MATERNITY | Long-duration leave                     |
| BIRTHDAY  | The birthday day off                    |
| TRAINING  | Formação; never touches the vacation balance, credited as worked time (decision 034) |
| OTHER     | Anything else                           |

Every type makes the employee unavailable for the overlapping dates. Vacation
entitlement is 22 working days a year plus the birthday. The remaining balance is editable per
employee and year (e.g. days carried over); the app stores the difference as an adjustment, so
later férias still count down from it (decision 035).

## Reduced working hours

An employee can have dated periods with fewer weekly hours than 40 (4–40h; any number of people
at once; no overlaps per person). Sara has one from 2026-10-05 at 30h. For a week touched by a
period the engine (decision 036):

- spreads what's left of the target after weekend/holiday shifts evenly over the weekdays the
  person can work, whole hours, max 8 (30h → 6h a day; a 30h weekend week → 6, 6, 5);
- never gives them the 08:00 opening or 22:00 closing slots; their shift starts at 09:00, no break;
- caps them at their own target and warns below target − 3; credits absences at target ÷ 5 a day;
- keeps anyone under 20h/week out of the weekend and holiday rotation;
- gives everyone else on reduced hours **one weekend in four, always pair A** (Sat morning + Sun
  afternoon), with Thursday–Friday as that week's folgas and the rest on Mon–Wed — Sara's
  arrangement from January 2027 (decision 038).

## Fixed weekday schedule

An employee can have dated periods with a fixed shift (4–8h, inside 08:00–22:00), worked Monday
to Friday. Jéssica has one from 2027-01-04: 10–18, open-ended (decision 040). While a period
covers a date the engine:

- leaves the person out of weekend and holiday crews, except that they fill into the weekend
  rotation when the others in that weekend and rested (not on last weekend) are fewer than four
  people or two pharmacists, so nobody works two weekends running (they then get the usual folgas);
- gives them exactly that shift on weekdays;
- if the week then has open hours without a pharmacist, plans it again with them flexible on
  weekdays for the whole week (still no weekends or holidays) and keeps that version when it
  has fewer uncovered hours, with an INFO message. January 2027 did the same: with Cristina
  away, Jéssica closed 14–22 all week.

## Database

SQLite at `%APPDATA%\PharmaciaScheduler\pharmacy.db`, for dev runs and the installed app
alike. Schema managed by Flyway (`src/main/resources/db/migration`).

```sql
employee(id, name, role, phone, email, notes, birthday)
employee_absence(id, employee_id, start_date, end_date, type, note)
public_holiday(id, date UNIQUE, name)
schedule_week(id, iso_year, iso_week, status, generated_at, published_at, last_edited_at,
              UNIQUE(iso_year, iso_week))
shift_assignment(id, schedule_week_id, employee_id, date, start_time, end_time,
                 break_start, break_end, UNIQUE(schedule_week_id, employee_id, date))
```

Dates are ISO text, times `HH:MM`. Shift templates are constants in code, not a table.

### Migrations

| Version | Purpose |
|---------|---------|
| V1  | Create tables |
| V2  | Seed the 10 employees |
| V3  | Seed public holidays for 2026–2027 |
| V4  | Seed Sara's maternity leave (2026) |
| V5  | Drop `employee.last_weekend_worked` |
| V6  | Add `schedule_week.last_edited_at` |
| V7  | Add employee phone, email, notes |
| V8  | Add employee birthday |
| V9–V10 | Add and populate `contract_hours` (later found to be wrong) |
| V11 | Drop `contract_hours` |
| V12 | Seed real history: 13 published weeks (ISO 23–35, 1 Jun–30 Aug 2026), 509 shifts, 13 férias ranges, from the Jun–Aug Excel (decision 032) |
| V13 | Seed real schedules 3 Aug 2026 – 7 Feb 2027 (27 weeks, 1142 shifts), replacing V12's planned August; 2027 weeks as DRAFT; ends Sara's maternity on 2026-10-04 (decision 033) |
| V14 | Records the training days from the seed as TRAINING absences (decision 034) |
| V15 | `working_hours` (reduced-hours periods; Sara 30h from 2026-10-05) and `holiday_balance_adjustment` (decisions 035, 036) |
| V16 | `fixed_schedule` (fixed weekday shift periods; Jéssica 10–18 from 2027-01-04) (decision 040) |

V12 uses `INSERT OR IGNORE`, so it is safe on a database that already holds some of
those weeks. Holidays for 2028 onward are generated by `HolidayGeneratorService`
(14 fixed dates + 4 Easter-derived, Computus algorithm) automatically, whenever a week of that
year is generated, regenerated or replanned, the Feriados page opens it, or the vacation balance
is computed for it.

## REST API

### Reference data

| Method | Endpoint | Purpose |
|--------|----------|---------|
| GET | `/api/employees` | All employees, with férias used/remaining |
| GET | `/api/employees/{id}` | One employee |
| PUT | `/api/employees/{id}` | Update name, role, contacts, notes, birthday, férias remaining |
| GET / POST | `/api/employees/{id}/working-hours` | Reduced-hours periods |
| DELETE | `/api/employees/{id}/working-hours/{periodId}` | Remove one |
| GET / POST | `/api/employees/{id}/fixed-schedule` | Fixed weekday shift periods |
| DELETE | `/api/employees/{id}/fixed-schedule/{periodId}` | Remove one |
| GET | `/api/absences?from=&to=` | Absences overlapping a date range |
| POST / PUT / DELETE | `/api/absences[/{id}]` | Manage absences |
| GET | `/api/holidays?year=` | Holidays for a year |
| POST / PUT / DELETE | `/api/holidays[/{id}]` | Manage holidays |

### Schedules

| Method | Endpoint | Purpose |
|--------|----------|---------|
| GET | `/api/schedules/weeks?year=&month=` | Weeks in a month with status |
| POST | `/api/schedules/weeks/{y}/{w}/generate` | Create a DRAFT week |
| GET | `/api/schedules/weeks/{y}/{w}` | Full week |
| PUT | `/api/schedules/weeks/{y}/{w}` | Save the whole grid and re-validate |
| POST | `/api/schedules/weeks/{y}/{w}/publish` | DRAFT → PUBLISHED; rejected if there are ERRORs |
| POST | `/api/schedules/weeks/{y}/{w}/regenerate` | Reset a DRAFT to engine output |
| POST | `/api/schedules/weeks/{y}/{w}/replan` | Keep the past, regenerate the rest, save as DRAFT |
| DELETE | `/api/schedules/weeks/{y}/{w}` | Delete a week |

Guard clauses: generating an existing week or regenerating a published one → 409;
publishing with errors → 422; unknown week or entity → 404.

Every week endpoint returns the same shape: days with nested assignments (hours
pre-computed, break subtracted), a summary per employee (`weeklyHours`,
`effectiveHours`, `OK`/`OVERTIME`/`UNDERTIME`), and validation messages
(`ERROR`/`WARNING`/`INFO`). The frontend does no time maths.

### Lifecycle

DRAFT is the working schedule and is freely editable. PUBLISHED is the committed record;
it can still be saved (status stays PUBLISHED, `last_edited_at` is updated). Use replan
for structural changes to a published week.

## Frontend

Sidebar with four pages:

- **Horários** — month view with a status per week (Publicada / Rascunho / Não gerada);
  click into a week grid (rows = days, columns = employees). Each cell shows the shift,
  the lunch break as an amber pill, and the hours; absences are tinted by type. Bottom
  row shows weekly totals coloured by status. Buttons: generate, save, publish,
  regenerate/replan, delete. Validation panel below the grid.
- **Disponibilidade** — absence calendar by month.
- **Funcionários** — card per employee: name, role, today's status (Disponível or the
  absence type), "<type> a partir de <date>" if an absence starts within 14 days, and
  férias remaining out of 22, plus badges for reduced hours ("30h/sem") and a fixed shift
  ("10:00–18:00"). Clicking a card opens the edit panel (decision 029), where the férias
  balance, reduced-hours periods and fixed-schedule periods are edited.
- **Feriados** — holidays per year, editable.

`index.html` is served with `Cache-Control: no-cache` and the hashed assets as immutable,
so a rebuild shows up without clearing the browser cache (decision 030).

## Packaging

`./mvnw -Pprod clean verify` builds the JAR and wraps it with jpackage into
`target/installer/Farmacia Scheduler-1.0.0.msi` (~134 MB). Requires WiX Toolset v3.14.1
on the build machine.

- The installer bundles a complete Java runtime (`--runtime-image ${java.home}`). A
  trimmed runtime crashed instantly on clean PCs because it lacked `java.sql` and
  `java.desktop` (decision 031).
- On launch the app opens a chromeless Edge or Chrome window (`--app=`), falling back to
  the default browser (decision 028).
- The install is per-machine and needs admin approval.
- Verify a clean install in Windows Sandbox before shipping.
- The version is hardcoded as `1.0.0` in the pom; bump it for new releases.

## Known gaps and backlog

- No type for off-counter work days ("feira"); the one instance in the seed data
  (Crisanta, 2026-06-26) is left unlogged.
- Weekend capacity: with Jéssica off weekends and Sara on one in four, the other four
  pharmacists each work every other weekend; one away leaves no slack.
- Fixed schedule combined with reduced hours for the same person isn't handled.
- Férias carried over from the previous year count against the current year.
- Schedule PDF export for the pharmacy wall.
- Warning when someone is scheduled on a day they have an absence.
- Validation message order is non-deterministic (cosmetic).
