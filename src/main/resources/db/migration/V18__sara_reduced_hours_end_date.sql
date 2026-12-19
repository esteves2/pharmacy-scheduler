-- V18: Sara's breastfeeding schedule (30h, from 2026-10-05) ends on 31 March 2027 for now.
-- Martim, 19 Dec 2026: "lets make the end date March for now, they can adjust".
-- Jéssica can change it on the Funcionários page. Decision 044.
UPDATE working_hours
SET end_date = '2027-03-31'
WHERE employee_id = (SELECT id FROM employee WHERE name = 'Sara')
  AND start_date = '2026-10-05'
  AND end_date IS NULL;
