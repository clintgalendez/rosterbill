-- Rates for the clients in timesheet.sql.
INSERT INTO rate_card
    (client_id, client_name, currency, hourly_rate, night_premium, overtime_multiplier)
VALUES
    ('00000000-0000-7000-8000-00000000c001', 'Harbour Lane Dental', 'USD', 12.00, 0.10, 1.25),
    ('00000000-0000-7000-8000-00000000c002', 'Fernwood Freight', 'AUD', 21.50, 0.15, 1.50)
ON CONFLICT DO NOTHING;
