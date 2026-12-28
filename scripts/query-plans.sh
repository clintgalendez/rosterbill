#!/usr/bin/env bash
# Measures the queries that run most, with and without the index each one relies on, against a large
# synthetic data set in a throwaway database. Prints a summary and saves the plans. Needs Docker.
set -euo pipefail
cd "$(dirname "$0")/.."

container=rosterbill-query-plans
plans=docs/performance/plans.txt
runs=9

docker run --detach --rm --name "$container" --env POSTGRES_PASSWORD=unused postgres:18-alpine >/dev/null
trap 'docker stop "$container" >/dev/null' EXIT
database() { docker exec -i "$container" psql -h 127.0.0.1 -U postgres -v ON_ERROR_STOP=1 -qAt "$@"; }
until docker exec "$container" pg_isready -q -h 127.0.0.1; do sleep 0.5; done

cat {timesheet,billing}-service/src/main/resources/db/migration/V*.sql docs/performance/data.sql | database

# explain INDEX KEEP|DROP QUERY: runs the query repeatedly, and undoes any change to the index
explain() {
  echo "BEGIN;"
  [[ $2 == KEEP ]] || echo "DROP INDEX $1;"
  for _ in $(seq "$runs"); do echo "EXPLAIN (ANALYZE, BUFFERS, COSTS OFF) $3;"; done
  echo "ROLLBACK;"
}

median_ms() { awk '/^Execution Time/ { print $3 }' | sort -n | sed -n "$((runs / 2 + 1))p"; }
pages() { awk '/Buffers: shared/ { n = 0; for (i = 1; i <= NF; i++) if ($i ~ /^(hit|read)=/) { split($i, a, "="); n += a[2] } print n; exit }'; }
last_plan() { awk '/^Execution Time/ { last = plan $0; plan = ""; next } { plan = plan $0 "\n" } END { print last }'; }

: >"$plans"
printf '| %-14s | %-22s | %14s | %11s | %11s | %8s |\n' \
  Query Index 'Without, pages' 'With, pages' 'Without, ms' 'With, ms'
printf '| --- | --- | ---: | ---: | ---: | ---: |\n'

compare() { # NAME INDEX QUERY
  local without with
  without=$(explain "$2" DROP "$3" | database)
  with=$(explain "$2" KEEP "$3" | database)
  printf '| %-14s | %-22s | %14s | %11s | %11s | %8s |\n' "$1" "\`$2\`" \
    "$(pages <<<"$without")" "$(pages <<<"$with")" \
    "$(median_ms <<<"$without")" "$(median_ms <<<"$with")"
  printf '==== %s, without %s\n\n%s\n\n==== %s, with %s\n\n%s\n\n' \
    "$1" "$2" "$(last_plan <<<"$without")" "$1" "$2" "$(last_plan <<<"$with")" >>"$plans"
}

# The first two are what Hibernate sends, with fewer columns selected.
shifts="SELECT s.*, a.*, c.*, p.* FROM shift s
  JOIN assignment a ON a.id = s.assignment_id
  JOIN client c ON c.id = a.client_id
  JOIN staff p ON p.id = s.staff_id"

compare "Approval queue" shift_pending "$shifts
  WHERE a.supervisor_id = make_id('8002', 7) AND s.status = 'SUBMITTED'
  ORDER BY s.starts_at DESC, s.id DESC FETCH FIRST 51 ROWS ONLY"

compare "Shift history" shift_history "$shifts
  WHERE s.staff_id = make_id('8002', 100) AND s.starts_at <= '2025-06-01Z'
    AND (s.starts_at < '2025-06-01Z' OR s.id < make_id('8004', 0))
  ORDER BY s.starts_at DESC, s.id DESC FETCH FIRST 51 ROWS ONLY"

compare "Outbox poll" outbox_event_pending "SELECT id, topic, message_key, payload::text
  FROM outbox_event WHERE published_at IS NULL
  ORDER BY created_at, id LIMIT 100 FOR UPDATE SKIP LOCKED"

compare "Client summary" invoice_line_invoice "SELECT i.period, count(*),
    sum(l.regular_day_minutes + l.regular_night_minutes + l.overtime_day_minutes
        + l.overtime_night_minutes), sum(l.amount)
  FROM invoice i JOIN invoice_line l ON l.invoice_id = i.id
  WHERE i.client_id = make_id('8001', 7) AND i.period >= '2025-01-01' AND i.period < '2026-01-01'
  GROUP BY i.period ORDER BY i.period"
