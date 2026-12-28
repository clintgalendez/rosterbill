# 6. Cache the client summary, evict after commit

Date: 2026-12-28

## Context

The yearly summary adds up every line of up to twelve invoices. It is read often and changes only when
a shift is billed.

## Decision

Cache it in Redis for ten minutes and evict the entry once the transaction that adds a line has
committed. If Redis fails, log it and use PostgreSQL. Nothing else is cached.

## Alternatives

- **Evict inside the transaction.** Another request could read the old total before the commit and
  cache it again.
- **A cache in each instance's memory.** Replicas would disagree after an eviction.
- **A running total on the invoice.** Fast, but a second copy of the truth that can drift.

## Consequences

A request that reads just before a commit can store its result just after the eviction, so a summary
can be up to ten minutes old in rare cases. Invoices are always read from the database, so what a
client is billed is never affected.
