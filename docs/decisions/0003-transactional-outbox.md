# 3. Events go through a transactional outbox

Date: 2026-12-28

## Context

Approving a shift changes the database and has to tell billing. Doing those as two separate writes
goes wrong if the process stops between them: either the shift is never billed, or billing hears
about an approval that was rolled back.

## Decision

The approval and its event are saved in one transaction. A relay in the same service polls for unsent
events, publishes them, and marks each one after Kafka confirms it. Relays on several instances share
the work with `FOR UPDATE SKIP LOCKED`.

## Alternatives

- **Publish after the commit.** Loses the event if the process stops at the wrong moment.
- **Kafka transactions.** They do not cover the PostgreSQL commit.
- **Change data capture**, for example Debezium. Avoids polling, but is another system to run for one
  event type.

## Consequences

- Delivery is at least once, so consumers must handle duplicates. See decision 4.
- Order is not guaranteed when several relays run. Billing does not need it.
- Events leave up to half a second after approval, and the relay polls even when there is nothing to
  send. A partial index keeps that cheap.
- Sent rows are deleted after seven days.
