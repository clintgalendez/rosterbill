-- Lets a GiST index combine equality on a uuid with overlap on a time range.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE client (
    id   uuid PRIMARY KEY,
    name text NOT NULL UNIQUE
);

CREATE TABLE staff (
    id            uuid PRIMARY KEY,
    email         text NOT NULL,
    full_name     text NOT NULL,
    password_hash text NOT NULL,
    role          text NOT NULL CHECK (role IN ('EMPLOYEE', 'SUPERVISOR', 'BILLING')),
    time_zone     text NOT NULL
);

CREATE UNIQUE INDEX staff_email_key ON staff (lower(email));

-- One person working for one client, answerable to one supervisor.
CREATE TABLE assignment (
    id            uuid PRIMARY KEY,
    staff_id      uuid NOT NULL REFERENCES staff,
    client_id     uuid NOT NULL REFERENCES client,
    supervisor_id uuid NOT NULL REFERENCES staff,
    UNIQUE (staff_id, client_id),
    UNIQUE (id, staff_id),
    CHECK (supervisor_id <> staff_id)
);

CREATE TABLE shift (
    id               uuid PRIMARY KEY,
    assignment_id    uuid NOT NULL,
    -- Repeated from assignment because an exclusion constraint cannot look across tables.
    -- The composite foreign key below keeps the two in step.
    staff_id         uuid NOT NULL,
    starts_at        timestamptz NOT NULL,
    ends_at          timestamptz NOT NULL,
    break_starts_at  timestamptz,
    break_ends_at    timestamptz,
    status           text NOT NULL CHECK (status IN ('SUBMITTED', 'APPROVED', 'REJECTED')),
    submitted_at     timestamptz NOT NULL,
    decided_by       uuid REFERENCES staff,
    decided_at       timestamptz,
    rejection_reason text,
    version          bigint NOT NULL,

    FOREIGN KEY (assignment_id, staff_id) REFERENCES assignment (id, staff_id),

    CONSTRAINT shift_length CHECK (
        ends_at > starts_at AND ends_at - starts_at <= interval '16 hours'
    ),
    -- A check passes when it evaluates to null, so half a break has to be ruled out explicitly.
    CONSTRAINT shift_break_complete CHECK (
        (break_starts_at IS NULL) = (break_ends_at IS NULL)
    ),
    CONSTRAINT shift_break_within_shift CHECK (
        break_starts_at >= starts_at AND break_ends_at <= ends_at
        AND break_ends_at > break_starts_at
    ),
    CONSTRAINT shift_decision_recorded CHECK (
        (status = 'SUBMITTED') = (decided_by IS NULL)
        AND (decided_by IS NULL) = (decided_at IS NULL)
        AND (status = 'REJECTED') = (rejection_reason IS NOT NULL)
    ),
    -- A person cannot be in two places at once. Rejected shifts give their slot back.
    CONSTRAINT shift_no_overlap EXCLUDE USING gist (
        staff_id WITH =,
        tstzrange(starts_at, ends_at) WITH &&
    ) WHERE (status <> 'REJECTED')
);
