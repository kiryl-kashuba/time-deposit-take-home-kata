-- Sample data for the "local" profile only (never part of db/migration).
-- Re-runnable: existing rows are left as they are.

INSERT INTO time_deposits (id, plan_type, days, balance)
VALUES (1, 'basic', 45, 1234567.00),
       (2, 'basic', 30, 10000.00),
       (3, 'student', 200, 5000.00),
       (4, 'student', 400, 5000.00),
       (5, 'premium', 45, 20000.00),
       (6, 'premium', 90, 20000.00),
       (7, 'internal', 120, 750.00)
ON CONFLICT (id) DO NOTHING;

INSERT INTO withdrawals (id, time_deposit_id, amount, date)
VALUES (1, 1, 500.00, DATE '2024-03-15'),
       (2, 1, 250.50, DATE '2024-06-01'),
       (3, 6, 1000.00, DATE '2024-05-20')
ON CONFLICT (id) DO NOTHING;

-- Explicit ids above do not advance the identity sequences.
SELECT setval(pg_get_serial_sequence('time_deposits', 'id'), (SELECT MAX(id) FROM time_deposits));
SELECT setval(pg_get_serial_sequence('withdrawals', 'id'), (SELECT MAX(id) FROM withdrawals));
