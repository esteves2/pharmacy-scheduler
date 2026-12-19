# 042 — Visual redesign (top bar, Plex type, shift bars)

**Date:** 2026-12-18
**Asked by:** Martim — "you made critiques to the design of the UI but did not change it at all,
only added some quality of life features." The direction below is mine, pending his review.
**Process:** frontend-design skill (plan, review against the brief, build, critique).

## Brief as I read it

The weekly rota for a neighbourhood pharmacy in Santa Cruz, Madeira. User: Jéssica, at the
back-office PC. Job: see who covers 08:00–22:00 each day and fix gaps fast.

## Direction

- **Signature element — shifts drawn on the day.** Each week-grid cell shows a bar on an
  08:00–22:00 scale under the times: openers sit left, closers right, a lunch break is a gap. Green
  for pharmacists, slate for técnicas, so "a pharmacist at opening and close" reads at a glance.
- **Top bar instead of the dark sidebar.** The green cross (the sign outside every Portuguese
  pharmacy) and the name lead; four tabs; today's date on the right. The grid gets the full window:
  all 10 people fit at 1024px (before: 7, then 8½).
- **Type:** IBM Plex Sans for the interface, Plex Sans Condensed for the week grid; both bundled
  with the app (`@fontsource`, it runs offline) and both with tabular figures. 1.2 scale from 14px.
- **Colour tokens** (`tailwind.config.js`): pharmacy green #17734A (actions, today, pharmacist
  bars), deep green #0F3D2A (brand name), cross green #1F8A4C, paper #F3F5F4 (page), ink #18211D /
  #55625C, rules #DDE3E0. No decorative colour.
- **Surfaces:** white sheets on the paper page with a hairline border; drop shadows removed.
- **One button vocabulary** (`.btn-primary`, `.btn-secondary`, `.btn-quiet`, `.btn-danger-quiet`).
- The employee cards stay (Martim's idea), without the soft shadow.

## Rejected while planning

- Keeping the dark green sidebar: the default admin-panel look, and it cost 240px the grid needs.
- A warm cream page with a serif display: a common generated look, wrong for a clinical tool.
- Colouring shifts by morning/evening: the bar's position already says that; colour carries role.
