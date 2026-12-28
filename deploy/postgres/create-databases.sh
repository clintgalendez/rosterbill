#!/bin/sh
# Gives each service its own database, which the other service's login cannot open.
set -eu

for service in timesheet billing; do
  case $service in
    timesheet) password=$TIMESHEET_DATABASE_PASSWORD ;;
    billing) password=$BILLING_DATABASE_PASSWORD ;;
  esac
  psql -v ON_ERROR_STOP=1 -v service="$service" -v password="$password" <<'SQL'
CREATE ROLE :"service" LOGIN PASSWORD :'password';
CREATE DATABASE :"service" OWNER :"service";
REVOKE CONNECT ON DATABASE :"service" FROM PUBLIC;
SQL
done
