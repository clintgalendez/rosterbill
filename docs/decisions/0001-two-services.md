# 1. Two services, each with its own database

Date: 2026-12-28

## Context

Recording work and billing for it are done by different people, change for different reasons, and have
different rules. Approvals must keep working when billing is down. Splitting a system also has a
price: network failures, duplicate messages, and more to deploy.

## Decision

Two services: timesheet-service owns staff, assignments and shifts, and billing-service owns rates and
invoices. Each has its own database and login. They share one thing, the event format in
`contracts/shift-approved.json`, which both test against.

There is no user interface. The project is about what happens behind an API, and a thin front end
would add code without showing more of that. Swagger UI covers trying it out.

## Alternatives

- **One application with two modules.** Simpler, and the right start for a small team. It would leave
  out the problems this project sets out to solve.
- **More services**, such as separate ones for sign-in or rates. Neither has a reason to be deployed on
  its own.
- **A shared library** for security settings and the event class. It would save about 40 lines, but
  tie the releases of both services together.

## Consequences

Billing copies the client name and staff name it needs. A client therefore exists in both services,
joined by ID, and a rate card has to be created before that client can be billed. Until then, the
client's shifts go to the dead-letter topic.
