-- V17: a public holiday can be a closed day (nobody works) instead of the usual reduced
-- Sunday-hours crew. Christmas is closed (Martim, Dec 2026). See decisions/043.
ALTER TABLE public_holiday ADD COLUMN closed INTEGER NOT NULL DEFAULT 0;

UPDATE public_holiday SET closed = 1 WHERE substr(date, 6, 5) = '12-25';
