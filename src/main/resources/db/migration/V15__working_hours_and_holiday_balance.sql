-- V15: per-employee working-hours periods (reduced hours) and manual vacation-balance adjustments.
-- See decisions/035 (vacation balance) and decisions/036 (reduced working hours).

-- A period during which an employee works a different number of hours per week than the
-- standard 40 (e.g. breastfeeding schedule, part-time). end_date NULL = open-ended.
CREATE TABLE working_hours (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    employee_id  INTEGER NOT NULL REFERENCES employee(id),
    start_date   TEXT    NOT NULL,
    end_date     TEXT,
    weekly_hours INTEGER NOT NULL,
    note         TEXT
);

-- Manual correction to an employee's vacation balance for one calendar year, in days
-- (positive = extra days, e.g. carried over; negative = fewer). The balance shown is
-- 22 + adjustment - férias days used that year.
CREATE TABLE holiday_balance_adjustment (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    employee_id INTEGER NOT NULL REFERENCES employee(id),
    year        INTEGER NOT NULL,
    days        INTEGER NOT NULL,
    UNIQUE(employee_id, year)
);

-- Sara returned on 2026-10-05 on a 30h/week breastfeeding schedule (Jéssica's email, 9 Dec 2026).
INSERT INTO working_hours (employee_id, start_date, end_date, weekly_hours, note)
VALUES (6, '2026-10-05', NULL, 30, 'Horário de amamentação');
