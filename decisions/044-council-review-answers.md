# 044 — Answers to the council review questions (Dec 2026)

**Date:** 2026-12-19
**Approved by:** Martim, in answer to the five questions in COUNCIL_REVIEW_2026-12.md.
**Files:** `V18__sara_reduced_hours_end_date.sql`, `EmployeeControllerTest.weeklyHours_reflectsTheActivePeriod`.
Rules 1 and 5 are not implemented yet; they are the spec for council items 4 and DOM-5.

## 1. Folgas when a weekend worker has férias that week

Martim: "look at people with férias and see when they next have folga."

The seeded real schedules (V12–V13, Jun 2026 – Feb 2027) have 8 weeks where a weekend worker
also had férias on some weekdays (Mon–Fri, W = worked, F = férias, - = folga):

| Week of | Person | Mon–Fri | Next week |
|---|---|---|---|
| 2026-08-17 | Cristina | `--FWW` | `WWWWW` |
| 2026-08-24 | Natty | `FFFFW` | `--WWW` |
| 2026-09-28 | Crisanta | `F--WW` | `-WWWW` |
| 2026-10-19 | Carolina | `FF--W` | `WWWWW` |
| 2026-11-09 | Cristina | `WWF--` | `WWWWW` |
| 2026-11-23 | Paulina | `--FWW` | `W-WWW` |
| 2026-11-30 | Jéssica | `FH-W-` | `WWWWW` (manager, fixed rules) |
| 2026-12-14 | Crisanta | `FF-W-` | `WWWW-` |

Rule derived from the data:
- A folga never lands on a férias day. The worker keeps both folgas.
- The folgas go on the free weekdays **next to the férias block**, so the time off runs together
  (5 of the 6 cases outside the manager and the full-week case).
- When férias leave no room for two folgas (Natty, 4 férias days), they carry over to Mon–Tue of
  the next week.
- Assumption not run by Martim: the same applies to TRAINING and SICK days known at generation.
  Crisanta's 2026-12-14 week splits the two folgas around one worked day; treated as an exception
  (coverage), not the rule.

## 2. Pair B overnight rest

Pair B (Sat 15–22 + Sun 08–14) is a weekend pattern. Martim: assume it is taken care of.
Accepted as is; the engine raises no rest-period check.

## 3. Carnaval

Kept as a generated holiday. Jéssica can change it on the Feriados page (open or closed, decision 043).

## 4. Sara's reduced hours

The 30h breastfeeding period now ends on 2027-03-31 (V18). The Funcionários page can't edit a
period in place: to change the end date, Jéssica removes the period and adds a new one. (Corrected
20 Dec 2026 after the council's second session; V18's own comment says "change it" and stays as is,
since editing an applied migration would break Flyway's checksum.) V18 only updates the seeded row (start 2026-10-05, no end date); if Jéssica
already edited that period in the UI, V18 leaves her version alone, without a warning.
`weeklyHours_reflectsTheActivePeriod` read today's date and expected 30h with no
end, so it would have failed from April 2027; it now expects 40h after the end date.

## 5. Special opening hours (24 Dec, 31 Dec)

Martim: "special hours are treated as a weekend day for hours open", so open 08:00–20:00 like a
Sunday. 1 Jan is already a holiday with those hours; 25 Dec is closed (decision 043).

Assumptions not run by Martim:
- Only the opening hours change. 24 and 31 Dec stay working days: weekday crew logic, folgas
  allowed, férias count them as working days, and they don't enter the holiday rotation.
- The 2026 Excel closed those days at 19:00 with 7 people (rules review §4); 08–20 replaces that.

## Follow-up answers (Martim, 20 Dec 2026, after the council's second session)

- **Which days a folga avoids:** "Folgas should avoid anything that isn't a work day at the time
  the schedule is set EXCEPT for sick days." So a folga never lands on férias, birthday, maternity,
  an existing FOLGA, a holiday or a closed day. A SICK day may hold a folga.
  Assumption not run by Martim: a TRAINING (Formação) day counts as a work day away from the
  counter, so a folga can't sit on it either (the person isn't free that day).
- **Starting data at the pharmacy:** the app seeds itself on first launch (V12–V18), as designed.
  No copy of Martim's database.
- **Install date:** probably after 1 Jan 2027, so the férias balance by year (DOM-3) becomes a
  must before install.
- **Folgas that don't fit in the week:** no automatic carry-over. Martim: usually people take
  their due folgas around the férias, so the days off run together. When two folgas don't fit,
  the week still generates and shows a WARNING naming the person and how many folgas fit, so
  Jéssica can tell them they're taking too many days off that week.
