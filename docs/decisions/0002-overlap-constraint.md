# 2. The database prevents overlapping shifts

Date: 2026-12-28

## Context

Two overlapping shifts for one person bill a client for hours nobody worked. Checking first and
inserting afterwards leaves a gap in which a second request can pass the same check.

## Decision

A PostgreSQL exclusion constraint on the person and the time range. Rejected shifts are left out of
it, so a corrected shift can take the same slot. The submit endpoint also locks the person's row
first. Without that lock, two overlapping inserts sometimes wait for each other and PostgreSQL reports
a deadlock instead of a conflict.

## Alternatives

- **Check in the application only.** Has the gap described above.
- **Serializable transactions.** Correct, but every caller then has to retry on serialization
  failures.
- **The lock without the constraint.** Works until some other code path forgets the lock.

## Consequences

The rule holds whatever writes to the table. It ties the service to PostgreSQL, which it already
relies on for `SKIP LOCKED` and partial indexes. `shift.staff_id` repeats a fact from `assignment`,
because an exclusion constraint cannot look across tables. A composite foreign key keeps them equal.
