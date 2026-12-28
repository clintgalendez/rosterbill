-- Synthetic data for scripts/query-plans.sh: 1,000 people under 50 supervisors with 300 shifts each,
-- and two years of invoices for 50 clients.
CREATE FUNCTION make_id(kind text, n bigint) RETURNS uuid IMMUTABLE LANGUAGE sql AS
$$ SELECT ('00000000-0000-7000-' || kind || '-' || lpad(n::text, 12, '0'))::uuid $$;

INSERT INTO client SELECT make_id('8001', n), 'Client ' || n FROM generate_series(1, 50) AS n;

INSERT INTO staff
SELECT make_id('8002', n), 'person' || n || '@example.com', 'Person ' || n, 'none',
       CASE WHEN n <= 50 THEN 'SUPERVISOR' ELSE 'EMPLOYEE' END, 'Asia/Manila'
FROM generate_series(1, 1050) AS n;

INSERT INTO assignment
SELECT make_id('8003', n), make_id('8002', n), make_id('8001', n % 50 + 1),
       make_id('8002', n % 50 + 1)
FROM generate_series(51, 1050) AS n;

-- One shift a day, inserted day by day as it would happen. The last three days await approval.
INSERT INTO shift (id, assignment_id, staff_id, starts_at, ends_at, status, submitted_at,
                   decided_by, decided_at, version)
SELECT make_id('8004', day * 10000 + n), make_id('8003', n), make_id('8002', n),
       start, start + interval '9 hours',
       CASE WHEN day > 297 THEN 'SUBMITTED' ELSE 'APPROVED' END,
       start + interval '9 hours',
       CASE WHEN day <= 297 THEN make_id('8002', n % 50 + 1) END,
       CASE WHEN day <= 297 THEN start + interval '1 day' END,
       1
FROM generate_series(1, 300) AS day
CROSS JOIN generate_series(51, 1050) AS n
CROSS JOIN LATERAL (SELECT timestamptz '2025-01-01 13:00Z' + day * interval '1 day') AS t (start)
ORDER BY day, n;

INSERT INTO outbox_event (id, topic, message_key, payload, created_at, published_at)
SELECT make_id('8005', n), 'shift-approved', 'key', jsonb_build_object('n', n),
       timestamptz '2025-01-01' + n * interval '1 second',
       CASE WHEN n <= 199900 THEN timestamptz '2025-01-01' + n * interval '1 second' END
FROM generate_series(1, 200000) AS n;

INSERT INTO rate_card
SELECT make_id('8001', n), 'Client ' || n, 'USD', 12.00, 0.10, 1.25 FROM generate_series(1, 50) AS n;

INSERT INTO invoice
SELECT make_id('8006', client * 100 + month), make_id('8001', client),
       (date '2024-01-01' + month * interval '1 month')::date, 'USD', 'DRAFT'
FROM generate_series(1, 50) AS client CROSS JOIN generate_series(0, 23) AS month;

-- 250 lines for each invoice, spread through the table because clients are billed side by side.
INSERT INTO invoice_line
SELECT make_id('8007', month * 1000000 + line * 100 + client),
       make_id('8006', client * 100 + month), gen_random_uuid(), 'Person ' || line,
       (date '2024-01-01' + month * interval '1 month')::date + line % 28, 60, 420, 60, 0, 119.40
FROM generate_series(0, 23) AS month
CROSS JOIN generate_series(1, 250) AS line
CROSS JOIN generate_series(1, 50) AS client
ORDER BY month, line, client;

VACUUM ANALYZE;
