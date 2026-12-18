-- V14: record the training-related days from Jéssica's Aug–Feb schedule as TRAINING absences.
-- V13 dropped them as plain days off. The Excel cells read "folga em falta form" (Paula) and
-- "folga formaç" (Carolina). TRAINING never counts against the 22-day vacation balance and is
-- credited as worked time for the hours check. See decisions/034.

INSERT INTO employee_absence (employee_id, start_date, end_date, type, note)
VALUES (1, '2026-09-18', '2026-09-18', 'TRAINING', 'Folga em falta (formação)');
INSERT INTO employee_absence (employee_id, start_date, end_date, type, note)
VALUES (1, '2026-09-23', '2026-09-23', 'TRAINING', 'Folga em falta (formação)');
INSERT INTO employee_absence (employee_id, start_date, end_date, type, note)
VALUES (8, '2026-11-26', '2026-11-27', 'TRAINING', 'Folga (formação)');
