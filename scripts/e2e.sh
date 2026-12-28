#!/usr/bin/env bash
# Follows one shift through the running system, from sign-in to an issued invoice, and checks every
# result. Needs the demo data, curl and jq. Safe to repeat: each run uses a new shift.
set -euo pipefail

timesheet=${TIMESHEET_URL:-http://localhost:8081}
billing=${BILLING_URL:-http://localhost:8082}
client=00000000-0000-7000-8000-00000000c001

fail() {
  echo "FAILED: $1" >&2
  exit 1
}

# request METHOD URL TOKEN [BODY] sets $status and $body
request() {
  local answer
  answer=$(curl -sS -X "$1" "$2" -w '\n%{http_code}' -H 'Content-Type: application/json' \
    ${3:+-H "Authorization: Bearer $3"} ${4:+-d "$4"})
  status=${answer##*$'\n'}
  body=${answer%$'\n'*}
}

expect() { # STATUS WHAT
  [[ $status == "$1" ]] || fail "$2: expected status $1 but got $status: $body"
  echo "ok  $2"
}

equal() { # ACTUAL EXPECTED WHAT
  [[ $1 == "$2" ]] || fail "$3: expected $2 but got $1"
  echo "ok  $3"
}

sign_in() {
  request POST "$timesheet/api/auth/token" "" "{\"email\":\"$1\",\"password\":\"demo-password\"}"
  [[ $status == 200 ]] || fail "sign in as $1: status $status: $body"
  jq -r .accessToken <<<"$body"
}

# Submits 21:00 to 07:00 in Manila with an unpaid hour, and approves it. Sets $shift.
approved_shift() { # DATE
  local next
  next=$(jq -rn --arg d "$1" '$d + "T00:00:00Z" | fromdate + 86400 | todate[:10]')
  request POST "$timesheet/api/shifts" "$employee" "$(jq -n \
    --arg client "$client" --arg day "$1" --arg next "$next" '{
      clientId: $client,
      start: ($day + "T21:00:00+08:00"), end: ($next + "T07:00:00+08:00"),
      breakStart: ($next + "T01:00:00+08:00"), breakEnd: ($next + "T02:00:00+08:00")}')"
  expect 201 "Mara submits a night shift on $1"
  shift=$(jq -r .id <<<"$body")
  equal "$(jq -c .workedMinutes <<<"$body")" \
    '{"regularDay":60,"regularNight":420,"overtimeDay":60,"overtimeNight":0}' \
    "it is split into day, night and overtime minutes"
  request POST "$timesheet/api/shifts/$shift/approve" "$supervisor"
  expect 200 "Theo approves it"
}

# Waits for the shift to reach a draft invoice. Sets $invoice to the invoice with its lines.
await_billed() { # SHIFT
  local id
  for _ in {1..60}; do
    request GET "$billing/api/invoices?clientId=$client&status=DRAFT&size=100" "$accounts"
    for id in $(jq -r '.items[].id' <<<"$body"); do
      request GET "$billing/api/invoices/$id" "$accounts"
      if jq -e --arg s "$1" 'any(.lines[]; .shiftId == $s)' <<<"$body" >/dev/null; then
        invoice=$body
        return
      fi
    done
    sleep 0.5
  done
  fail "shift $1 was not billed within 30 seconds"
}

line_amount() { # SHIFT
  jq --arg s "$1" '.lines[] | select(.shiftId == $s) | .amount * 100 | round' <<<"$invoice"
}

request GET "$timesheet/api/shifts" ""
expect 401 "requests without a token are refused"
employee=$(sign_in mara@example.com)
supervisor=$(sign_in theo@example.com)
accounts=$(sign_in priya@example.com)
request GET "$billing/api/invoices" "$supervisor"
expect 403 "a supervisor cannot read invoices"

# A month of its own, so that repeated runs do not meet each other's shifts or issued invoices.
request GET "$billing/api/invoices?clientId=$client&size=100" "$accounts"
month=$(jq -r '[.items[].month | select(. < "2020")] | max // "2000-01" | . + "-01T00:00:00Z"
  | fromdate + 32 * 86400 | todate[:7]' <<<"$body")

approved_shift "$month-10"
first=$shift
await_billed "$first"
# 1 h x 12.00 + 7 h x 12.00 x 1.10 + 1 h x 12.00 x 1.25
equal "$(line_amount "$first")" 11940 "billing prices it at USD 119.40"
equal "$(jq -r .invoice.month <<<"$invoice")" "$month" "it is on the invoice for $month"

issued=$(jq -r .invoice.id <<<"$invoice")
request POST "$billing/api/invoices/$issued/issue" "$accounts"
expect 200 "Priya issues the invoice"
request POST "$billing/api/invoices/$issued/issue" "$accounts"
expect 409 "it cannot be issued twice"

approved_shift "$month-20"
await_billed "$shift"
[[ $(jq -r .invoice.month <<<"$invoice") > $month ]] || fail "late shift was not carried forward"
echo "ok  a late shift for $month goes on a later invoice"
request GET "$billing/api/invoices/$issued" "$accounts"
equal "$(jq '.invoice.total * 100 | round' <<<"$body")" 11940 "the issued invoice has not changed"

request GET "$billing/api/clients/$client/summary?year=${month:0:4}" "$accounts"
equal "$(jq --arg m "$month" '.months[] | select(.month == $m) | .minutes' <<<"$body")" 540 \
  "the yearly summary counts its 9 hours"

echo "All checks passed."
