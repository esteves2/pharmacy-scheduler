# 035 — Vacation balance can be adjusted by hand

**Date:** 2026-12-18
**Approved by:** Martim — "make it so the user can adjust holidays remaining manually … it can
be adjusted if needs change." Mechanism below is my call.
**Files:** migration `V15`, `model/HolidayBalanceAdjustment`, `EmployeeController`,
`EmployeesPage.tsx`

## What

"Dias restantes" in the employee edit panel is now an editable number. Saving it stores the
difference from the computed balance as an **adjustment** for the current calendar year
(`holiday_balance_adjustment`: employee, year, ±days).

    remaining = 22 + adjustment − férias days used this year

## Why an adjustment, not an overwritten number

If the screen stored the typed number itself, every férias entered afterwards would be ignored
and the figure would go stale. Storing the *difference* means the manager's correction sticks
and later férias still count down from it. Typing back the computed value deletes the
adjustment.

This covers: days carried over from the previous year (e.g. Jéssica's "férias 26"), férias taken
before the app had data (Jan–May 2026), and any one-off agreement.

## Other changes

- The balance is **no longer clamped at 0**. A negative number (overdrawn) is real information;
  it shows in red on the card and in the panel.
- Adjustments are per year. On 1 January the new year starts at 22 again with no adjustment,
  unless the manager enters one.

## Not done

- No history of who changed the balance or why. If that's needed for disputes, add a note field
  and a changed-at timestamp.
