#!/bin/sh
# Loads the demo data. Running it again changes nothing.
set -eu

host=${POSTGRES_HOST:-postgres}
load() {
  PGPASSWORD=$2 psql -h "$host" -U "$1" -d "$1" -v ON_ERROR_STOP=1 -q -f "$(dirname "$0")/$1.sql"
}

load timesheet "$TIMESHEET_DATABASE_PASSWORD"
load billing "$BILLING_DATABASE_PASSWORD"
echo "Demo data is ready."
