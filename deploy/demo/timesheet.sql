-- Invented people and companies. Everyone's password is demo-password.
BEGIN;

INSERT INTO client (id, name) VALUES
    ('00000000-0000-7000-8000-00000000c001', 'Harbour Lane Dental'),
    ('00000000-0000-7000-8000-00000000c002', 'Fernwood Freight')
ON CONFLICT DO NOTHING;

INSERT INTO staff (id, email, full_name, password_hash, role, time_zone)
SELECT id::uuid, email, full_name,
       '{bcrypt}$2y$10$vvEoyO4ws.RHlB7FFQG94.mC0Cwi3sOzKOPtRwiCiN7M8kSNEXcwK',
       role, 'Asia/Manila'
FROM (VALUES
    ('00000000-0000-7000-8000-00000000a001', 'mara@example.com', 'Mara Santos', 'EMPLOYEE'),
    ('00000000-0000-7000-8000-00000000a002', 'jon@example.com', 'Jon Reyes', 'EMPLOYEE'),
    ('00000000-0000-7000-8000-00000000a003', 'ines@example.com', 'Ines Cruz', 'EMPLOYEE'),
    ('00000000-0000-7000-8000-00000000a101', 'theo@example.com', 'Theo Lim', 'SUPERVISOR'),
    ('00000000-0000-7000-8000-00000000a201', 'priya@example.com', 'Priya Nair', 'BILLING')
) AS people (id, email, full_name, role)
ON CONFLICT DO NOTHING;

INSERT INTO assignment (id, staff_id, client_id, supervisor_id) VALUES
    ('00000000-0000-7000-8000-00000000b001', '00000000-0000-7000-8000-00000000a001',
     '00000000-0000-7000-8000-00000000c001', '00000000-0000-7000-8000-00000000a101'),
    ('00000000-0000-7000-8000-00000000b002', '00000000-0000-7000-8000-00000000a002',
     '00000000-0000-7000-8000-00000000c001', '00000000-0000-7000-8000-00000000a101'),
    ('00000000-0000-7000-8000-00000000b003', '00000000-0000-7000-8000-00000000a003',
     '00000000-0000-7000-8000-00000000c002', '00000000-0000-7000-8000-00000000a101')
ON CONFLICT DO NOTHING;

-- Five nights each at the start of last month, 21:00 to 07:00 in Manila with an unpaid hour at
-- 01:00, all waiting for approval.
INSERT INTO shift (id, assignment_id, staff_id, starts_at, ends_at, break_starts_at, break_ends_at,
                   status, submitted_at, version)
SELECT ('00000000-0000-7000-8000-0000000' || right(a.id::text, 1) || '000' || night)::uuid,
       a.id, a.staff_id,
       start, start + interval '10 hours', start + interval '4 hours', start + interval '5 hours',
       'SUBMITTED', start + interval '10 hours', 0
FROM assignment a
CROSS JOIN generate_series(1, 5) AS night
CROSS JOIN LATERAL (
    SELECT (date_trunc('month', now() AT TIME ZONE 'Asia/Manila') - interval '1 month'
            + (night - 1) * interval '1 day' + interval '21 hours') AT TIME ZONE 'Asia/Manila' AS start
) AS times
WHERE a.id::text LIKE '00000000-0000-7000-8000-00000000b00_'
ON CONFLICT DO NOTHING;

COMMIT;
