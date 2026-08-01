# 029 — Employees tab as status cards

**Date:** 2026-07-09
**Approved by:** Martim (asked for a card layout with status + remaining holiday)
**File:** `frontend/src/pages/EmployeesPage.tsx` (frontend only)

## What changed

The Funcionários tab went from a single-column list to a responsive card grid
(1 / 2 / 3 columns). Each card shows the name, the role badge (Farmacêutica /
Técnica), a status pill, and remaining holiday. Clicking a card opens the same
edit slide-over as before — unchanged.

## Status model — "today + upcoming"

Status is derived on the client from the absence data, no backend change. On load
the page fetches absences for **today through today + 14 days** (`absenceApi.list`,
the same source the schedule view uses).

- If an absence covers today, the pill shows that type: Férias, Doença, Folga,
  Maternidade, Aniversário, or Ausência (OTHER).
- Otherwise the pill shows **Disponível**, and if the person has an absence
  starting within the 14-day window, a sub-line reads e.g. *"Férias a partir de
  14 jul"*.

### Assumptions worth flagging

- **14-day upcoming window** is a pick, not a requirement. Long enough to warn of
  imminent leave, short enough that a holiday two months out doesn't clutter the
  card. Easy to change (one constant).
- **"Disponível" only means "no absence today."** It does not check the published
  schedule, so it says nothing about whether the person is actually rostered
  today or what shift they're on. If Martim wants "working 09–17 today" that's a
  bigger change (needs the week's schedule per person).
- **Colours diverge from the schedule view on purpose.** The cards use green for
  *Disponível* (the "in" state reads as green), so Férias is blue here — whereas
  the schedule cell paints Férias green. If the mismatch is annoying, the fix is
  to recolour one of them; flagged rather than silently reconciled.

## Not changed

Backend, the edit slide-over, and the holiday-balance maths are untouched. Contact
and the notes 📝 marker were dropped from the card face (Martim chose remaining
holiday + role only); both are still in the edit panel.
