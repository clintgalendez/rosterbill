-- Measured in docs/performance.

-- The approval queue. Few shifts are waiting at any time, so this stays small as the table grows.
CREATE INDEX shift_pending ON shift (assignment_id) WHERE status = 'SUBMITTED';

-- One person's shifts, newest first, in the order the list endpoint pages through them.
CREATE INDEX shift_history ON shift (staff_id, starts_at DESC, id DESC);
