# Council review (19 Dec 2026): assumptions and decisions not yet approved by Martim

Context: Martim asked for a council of reviewers to audit the app and debate changes. No code was changed. The full review is in Documents\Claude\Projects\Pharmacy Scheduler\COUNCIL_REVIEW_2026-12.md.

Assumptions and decisions taken during the review:
- Reviewed a copy of main @ 68c8c5c (src, frontend, decisions, pom, CLAUDE.md, README). mvnw and pharmacy.db were left out of the copy. Reason: keep the copy small and never touch the live DB.
- No reviewer could build or run tests (Maven Central unreachable from the review workspace). Every finding is from code tracing. Reason: time cap of 15 minutes ruled out building on Martim's PC.
- Release 1 ordering (backup first, then installer versioning, Sunday replan, folga placement, server guards) is the council's recommendation, not an approved plan. Reason: 4 of 6 reviewers ranked backup first because data loss is the one failure a later update can't undo.
- Treated "folgas must avoid absence days" as a bug fix, but left open whether a folga displaced by férias moves or is lost. Reason: that is a staffing policy for Martim/Jéssica.
- Did not treat the Pair B 10h overnight gap as a violation. Reason: depends on whether an exemption or collective agreement applies; flagged as a question.
- A scratch archive was written to target\council\ for the review; `mvn clean` removes it.
