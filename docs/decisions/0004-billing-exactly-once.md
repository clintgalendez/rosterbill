# 4. Each shift is billed once, and issued invoices never change

Date: 2026-12-28

## Context

Events can arrive twice, late, or at the same moment. An invoice that has been sent to a client must
stay as it was.

## Decision

- `invoice_line.shift_id` is unique. The service checks for an existing line first, and the constraint
  settles the case where two copies are handled together.
- Adding a line and issuing an invoice take the same row lock.
- Each line stores its amount, and issuing stores the client's name. Later changes to a rate card do
  not reach an issued invoice.
- A shift for a month that has been issued goes on the client's next open invoice.
- Malformed events go straight to a dead-letter topic. Other failures go there after two retries.
  While the database is unavailable, the consumer keeps retrying instead.

## Alternatives

- **A table of processed event IDs.** Would miss the same shift announced by two different events. The
  shift is what must not be billed twice.
- **Reopen the issued invoice.** The client's copy would no longer match.
- **A separate credit or adjustment document.** What a full billing system would do. It is more than
  this project needs.

## Consequences

A late shift can appear on an invoice for a later month, and its line shows the date it was worked.
Dead letters need someone to look at them, so they are counted in a metric. There is no tool to send
them again yet.
