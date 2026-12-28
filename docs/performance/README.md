# Query plans

Four queries run constantly over tables that only grow. This page shows what each one costs with and
without the index it relies on.

| Query          | Index                  | Without, pages | With, pages | Without, ms | With, ms |
| --- | --- | ---: | ---: | ---: | ---: |
| Approval queue | `shift_pending`        |           5961 |         299 |       8.731 |    0.213 |
| Shift history  | `shift_history`        |           6232 |         312 |       7.808 |    0.106 |
| Outbox poll    | `outbox_event_pending` |           2873 |         203 |       3.920 |    0.044 |
| Client summary | `invoice_line_invoice` |           4297 |        2194 |      19.346 |    0.972 |

A page is 8 kB, read from memory or disk. Page counts barely change between runs, so they are the
number to compare. Times are the median of nine runs in Docker on a 10-core Apple silicon laptop with
the data already in memory, and will differ elsewhere. The full plans are in [plans.txt](plans.txt).

To reproduce the table: `./scripts/query-plans.sh`. It loads [data.sql](data.sql) into a throwaway
PostgreSQL 18: 300,000 shifts, 200,000 outbox events and 300,000 invoice lines, all synthetic.

## Why these indexes

- **Approval queue** (`shift_pending`). Supervisors look at shifts that are waiting, which are about 1%
  of the table. A partial index holds only those rows, so it stays small however long the history
  gets, and approving a shift removes its entry.
- **Shift history** (`shift_history`). The columns match the filter and then the sort order of the list
  endpoint. PostgreSQL walks the index and stops after one page of results, with nothing to sort. The
  cursor condition includes `starts_at <= ?`, which looks redundant but gives the index a place to
  start.
- **Outbox poll** (`outbox_event_pending`). The relay polls twice a second and usually finds nothing.
  This partial index covers unpublished rows only.
- **Client summary** (`invoice_line_invoice`). Finds the lines of each invoice. It still reads many
  pages, because it adds up 3,000 lines. The result is cached, so this runs only after a change.

## What was left out

- An index on `assignment.supervisor_id`. With 1,000 assignments, reading the whole table takes 12
  pages.
- Indexes for every filter combination on the invoice list. A client has twelve invoices a year.

Each index slows down inserts a little, so an index has to earn its place here first.

## Keeping it that way

`ShiftIndexTest` calls the list endpoint against 20,000 shifts and fails if PostgreSQL stops using
`shift_pending` or `shift_history`.
