-- Money and rates are plain numeric, which keeps the scale they are written with.
CREATE TABLE rate_card (
    client_id           uuid PRIMARY KEY,
    client_name         text NOT NULL,
    currency            text NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    hourly_rate         numeric NOT NULL CHECK (hourly_rate > 0),
    -- 0.10 adds 10% to every night hour.
    night_premium       numeric NOT NULL CHECK (night_premium >= 0),
    -- 1.25 bills an overtime hour as an hour and a quarter.
    overtime_multiplier numeric NOT NULL CHECK (overtime_multiplier >= 1)
);

CREATE TABLE invoice (
    id        uuid PRIMARY KEY,
    client_id uuid NOT NULL REFERENCES rate_card,
    -- The first day of the month being billed.
    period    date NOT NULL CHECK (extract(day FROM period) = 1),
    currency  text NOT NULL,
    status    text NOT NULL CHECK (status IN ('DRAFT', 'ISSUED')),
    issued_at timestamptz,
    UNIQUE (client_id, period),
    CHECK ((status = 'ISSUED') = (issued_at IS NOT NULL))
);

CREATE TABLE invoice_line (
    id                     uuid PRIMARY KEY,
    invoice_id             uuid NOT NULL REFERENCES invoice,
    -- Unique, so a redelivered event can never bill the same shift twice.
    shift_id               uuid NOT NULL UNIQUE,
    staff_name             text NOT NULL,
    work_date              date NOT NULL,
    regular_day_minutes    integer NOT NULL CHECK (regular_day_minutes >= 0),
    regular_night_minutes  integer NOT NULL CHECK (regular_night_minutes >= 0),
    overtime_day_minutes   integer NOT NULL CHECK (overtime_day_minutes >= 0),
    overtime_night_minutes integer NOT NULL CHECK (overtime_night_minutes >= 0),
    amount                 numeric NOT NULL CHECK (amount >= 0)
);

CREATE INDEX invoice_line_invoice ON invoice_line (invoice_id, work_date);
