# 041 — UI improvements from the design critique

**Date:** 2026-12-18
**Approved by:** Martim — "I want you to improve on the UI. You can then show it to me once you are
done and we can decide if we like it." Specific choices below are mine, pending his review.
**Basis:** design critique of the four pages (23/40, "acceptable"), using the impeccable-review and
web-design-guidelines skills.

## What changed

- **Shared absence palette** (`frontend/src/ui/absence.ts`). One colour per type on every page.
  Férias moves to blue everywhere (it was green in the grid and calendar, blue on the cards), so
  green only means the brand, "Disponível" and "Publicada". Text keeps 4.5:1 contrast. The
  "30h/sem" and fixed-shift badges go neutral grey (they clashed with Formação and Férias).
- **Month view** shows each day's public holiday and who is away (up to 3 names, then "+n fora"),
  a week number, and a status pill. The coloured bar down the left of each row is gone.
- **Disponibilidade**: holiday columns tinted and marked "F" with the name on hover; clicking an
  absence opens an edit form (delete is inside it, with a confirmation step) instead of only a
  delete dialog; an "Adicionar ausência" button opens the form with a person picker, so it works
  without the mouse; bars are real buttons with accessible names.
- **Week grid**: fixed column order every week (pharmacists, then técnicas, by id) instead of by
  average start time; sticky day column; narrower columns; cells are buttons with accessible names;
  weekend rows neutral grey instead of blue/purple; "Regenerar horário" now says what it does
  ("Gerar de novo" on a draft, "Replanear a partir de hoje" on a published week); delete is a quiet
  text button; validation labels Erro / Aviso / Nota with the hour shown.
- **Whole app**: visible keyboard focus ring; Esc closes every dialog and side panel; reduced
  motion respected; sidebar shows "Farmácia Esperança"; missing accents fixed ("alterações",
  "horário", "ação"); "…" instead of "...".
- **Errors**: the client turns server errors into Portuguese messages (`ApiError`), and the backend
  now returns the reason of a `ResponseStatusException` as `{"message": …}`; before, Spring dropped
  it and the UI showed "409 Conflict: {json}".
- **Validator wording**: "Equipa abaixo do objectivo (2 < 3)" → "Só 2 pessoas ao serviço
  (objetivo 3)", and the same for the minimum.

## Assumptions not run by Martim

- Férias blue, holiday orange, neutral badges: colour choices are mine.
- Fixed column order by role then id. If Jéssica prefers the old start-time order, it is one line.
- The month view shows absences only for days inside the month, to keep the edges quiet.
