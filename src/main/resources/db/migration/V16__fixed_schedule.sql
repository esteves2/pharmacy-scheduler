-- V16: per-employee fixed weekday schedules. See decisions/040.

-- A period during which an employee works the same shift Monday to Friday and no weekends or
-- public holidays. Times are 'HH:MM'. end_date NULL = open-ended.
CREATE TABLE fixed_schedule (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    employee_id INTEGER NOT NULL REFERENCES employee(id),
    start_date  TEXT    NOT NULL,
    end_date    TEXT,
    start_time  TEXT    NOT NULL,
    end_time    TEXT    NOT NULL,
    note        TEXT
);

-- Jéssica works 10-18 Monday to Friday from January 2027 (her email of 9 Dec 2026; the
-- January schedule she published follows it).
INSERT INTO fixed_schedule (employee_id, start_date, end_date, start_time, end_time, note)
SELECT id, '2027-01-04', NULL, '10:00', '18:00', 'Horário fixo'
FROM employee WHERE name = 'Jéssica';
