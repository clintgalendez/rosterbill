# rosterbill

[![CI](https://github.com/clintgalendez/rosterbill/actions/workflows/ci.yml/badge.svg)](https://github.com/clintgalendez/rosterbill/actions/workflows/ci.yml)

Turns approved shifts into client invoices.

Staffing providers bill clients by the hour, and the hours are awkward. Night shifts cross midnight,
night and overtime premiums overlap, and clocks change. The same approval can reach billing twice, or
arrive after the month's invoice has gone out. Each of these can put a wrong amount on an invoice.

rosterbill is a backend that handles that path in two services:

- **timesheet-service** records shifts, prevents overlaps, and lets supervisors approve or reject them.
- **billing-service** prices each approved shift exactly once and builds monthly invoices, which never
  change once issued.

All people, companies and rates in this repository are invented.

## What it looks like

`make e2e` follows one shift through the running system and checks every result:

```text
ok  requests without a token are refused
ok  a supervisor cannot read invoices
ok  Mara submits a night shift on 2000-11-10
ok  it is split into day, night and overtime minutes
ok  Theo approves it
ok  billing prices it at USD 119.40
ok  it is on the invoice for 2000-11
ok  Priya issues the invoice
ok  it cannot be issued twice
ok  Mara submits a night shift on 2000-11-20
ok  it is split into day, night and overtime minutes
ok  Theo approves it
ok  a late shift for 2000-11 goes on a later invoice
ok  the issued invoice has not changed
ok  the yearly summary counts its 9 hours
All checks passed.
```

One event ID follows a shift through the logs of both services (shortened here):

```text
02:44:54.236 timesheet-service [6914300c] Shift 00000000-0000-7000-8000-000000020001 approved by 00000000-0000-7000-8000-00000000a101
02:44:54.464 timesheet-service [6914300c] Published event
02:44:54.469 billing-service   [6914300c] Billed shift 00000000-0000-7000-8000-000000020001
```

## Tech stack

| Area | Used here |
| --- | --- |
| Language and framework | Java 25, Spring Boot 4.2 (MVC, Security, Data JPA, Kafka, Cache, Actuator) |
| Data | PostgreSQL 18, Flyway, Hibernate, Redis 8 |
| Messaging | Apache Kafka 4 |
| Tests | JUnit, AssertJ, Mockito, Testcontainers, Awaitility |
| Build and quality | Gradle, Error Prone, google-java-format, dependency lock files |
| Delivery | Docker, Kubernetes with Kustomize, GitHub Actions, Dependabot |

## Architecture

```mermaid
flowchart TB
  staff([Staff and supervisors]) -->|submit, approve| T
  accounts([Billing team]) -->|review, issue| B

  subgraph timesheet-service
    T[Shift API] -->|shift and event,<br/>one transaction| TDB[(PostgreSQL)]
    TDB -->|unsent events| R[Outbox relay]
  end

  R -->|shift-approved| K[[Kafka]]

  subgraph billing-service
    L[Event listener] -->|price, add line| BDB[(PostgreSQL)]
    B[Invoice API] --> BDB
    B -->|yearly summary| C[(Redis)]
  end

  K --> L
  L -->|cannot be processed| D[[Dead-letter topic]]
```

1. A supervisor approves a shift. The approval and an event are saved in one transaction.
2. A relay publishes the event to Kafka and marks it as sent. If Kafka is away, the event waits.
3. billing-service prices the shift and adds it to the client's draft invoice. A repeated event
   changes nothing.
4. The billing team issues the invoice. Shifts approved later go on the next open one.

The services share no database and no code. They share an event format, recorded in
[contracts/shift-approved.json](contracts/shift-approved.json), which both test against.

## Quick start

You need Docker with Compose, `make`, and `curl` and `jq` for the examples.

```sh
git clone https://github.com/clintgalendez/rosterbill.git
cd rosterbill
make up
```

This builds and starts everything and loads demo data. The APIs can then be tried in a browser:

- Timesheet: <http://localhost:8081/swagger-ui.html>
- Billing: <http://localhost:8082/swagger-ui.html>

Everyone's password is `demo-password`:

| Sign in as | Role | Can |
| --- | --- | --- |
| `mara@example.com`, `jon@example.com`, `ines@example.com` | Employee | Submit shifts and see their own |
| `theo@example.com` | Supervisor | Approve or reject the team's shifts |
| `priya@example.com` | Billing | Manage rates and invoices |

Or from a terminal. This helper signs someone in and prints their token:

```sh
token() {
  curl -s localhost:8081/api/auth/token -H 'Content-Type: application/json' \
    -d "{\"email\": \"$1@example.com\", \"password\": \"demo-password\"}" | jq -r .accessToken
}
```

Theo approves the oldest shift that is waiting:

```sh
theo=$(token theo)
id=$(curl -s 'localhost:8081/api/shifts?status=SUBMITTED&limit=100' \
  -H "Authorization: Bearer $theo" | jq -r '.items[-1].id')
curl -s -X POST "localhost:8081/api/shifts/$id/approve" -H "Authorization: Bearer $theo" | jq
```

Billing picks it up within a second, and Priya can then see it on a draft invoice:

```sh
sleep 1
priya=$(token priya)
curl -s 'localhost:8082/api/invoices?status=DRAFT' -H "Authorization: Bearer $priya" | jq
```

`make down` stops everything, `make reset` also deletes the data, and `make help` lists the rest. Ports
and passwords are set in `.env`, which is created from [.env.example](.env.example).

## Tests

```sh
make test   # formatting, static analysis, unit and integration tests: needs JDK 25 and Docker
make e2e    # the whole flow against the stack that `make up` started
make kind   # the same flow on a local Kubernetes cluster: needs kind and kubectl
```

Integration tests run against real PostgreSQL, Kafka and Redis in containers, because the behaviour
that matters most here is theirs. Some of what they check:

- Two overlapping shifts submitted at the same moment leave exactly one.
- Events recorded while Kafka is paused go out when it returns.
- An invoice issued while a shift arrives keeps its total, and the shift is still billed.
- Losing the database fails the readiness probe but not the liveness probe.

CI runs all three on every pull request.

## Project structure

```text
timesheet-service/   shifts, staff, sign-in and the outbox
billing-service/     event intake, rate cards, invoices and the client summary
contracts/           the event format both services test against
buildSrc/            build rules shared by both services
deploy/              Kubernetes manifests, database setup and demo data
scripts/             end-to-end checks, kind deployment and query measurements
docs/decisions/      why things are the way they are
docs/performance/    query plans with and without each index
```

Inside each service, code is grouped by feature (`shift`, `invoice`, `intake`) rather than by layer.

## Skills demonstrated

| Skill | Where to look |
| --- | --- |
| Java and object-oriented design | [WorkedTimeCalculator](timesheet-service/src/main/java/io/rosterbill/timesheet/shift/WorkedTimeCalculator.java), [Shift](timesheet-service/src/main/java/io/rosterbill/timesheet/shift/Shift.java), [RateCard](billing-service/src/main/java/io/rosterbill/billing/ratecard/RateCard.java) |
| REST APIs with Spring MVC | [ShiftController](timesheet-service/src/main/java/io/rosterbill/timesheet/shift/ShiftController.java), [ApiExceptionHandler](timesheet-service/src/main/java/io/rosterbill/timesheet/web/ApiExceptionHandler.java), [#18](https://github.com/clintgalendez/rosterbill/pull/18) |
| Spring Security | [SecurityConfiguration](timesheet-service/src/main/java/io/rosterbill/timesheet/security/SecurityConfiguration.java), [#17](https://github.com/clintgalendez/rosterbill/pull/17) |
| Spring Data JPA and transactions | [ShiftBilling](billing-service/src/main/java/io/rosterbill/billing/invoice/ShiftBilling.java), [InvoiceRepository](billing-service/src/main/java/io/rosterbill/billing/invoice/InvoiceRepository.java), [#21](https://github.com/clintgalendez/rosterbill/pull/21) |
| PostgreSQL schema design | [First migration](timesheet-service/src/main/resources/db/migration/V1__staff_and_shifts.sql), [decision 2](docs/decisions/0002-overlap-constraint.md), [#16](https://github.com/clintgalendez/rosterbill/pull/16) |
| SQL query optimisation | [Measured query plans](docs/performance/README.md), [ShiftIndexTest](timesheet-service/src/test/java/io/rosterbill/timesheet/shift/ShiftIndexTest.java), [#27](https://github.com/clintgalendez/rosterbill/pull/27) |
| Microservices and events with Kafka | [OutboxRelay](timesheet-service/src/main/java/io/rosterbill/timesheet/outbox/OutboxRelay.java), [KafkaConfiguration](billing-service/src/main/java/io/rosterbill/billing/intake/KafkaConfiguration.java), [#19](https://github.com/clintgalendez/rosterbill/pull/19), [#20](https://github.com/clintgalendez/rosterbill/pull/20) |
| Redis and caching | [ClientSummaryService](billing-service/src/main/java/io/rosterbill/billing/summary/ClientSummaryService.java), [decision 6](docs/decisions/0006-summary-cache.md), [#22](https://github.com/clintgalendez/rosterbill/pull/22) |
| Unit and integration testing | [ShiftApiTest](timesheet-service/src/test/java/io/rosterbill/timesheet/shift/ShiftApiTest.java), [ShiftIntakeTest](billing-service/src/test/java/io/rosterbill/billing/intake/ShiftIntakeTest.java), [e2e.sh](scripts/e2e.sh) |
| Troubleshooting and reliability | [#23](https://github.com/clintgalendez/rosterbill/pull/23) describes a hang found by the probe test and how it was fixed |
| Docker and Kubernetes | [Dockerfile](Dockerfile), [compose.yaml](compose.yaml), [deploy/k8s](deploy/k8s), [#24](https://github.com/clintgalendez/rosterbill/pull/24), [#26](https://github.com/clintgalendez/rosterbill/pull/26) |
| CI/CD | [ci.yml](.github/workflows/ci.yml), [dependabot.yml](.github/dependabot.yml) |
| Observability | [IntakeMetrics](billing-service/src/main/java/io/rosterbill/billing/intake/IntakeMetrics.java), [HealthProbesTest](billing-service/src/test/java/io/rosterbill/billing/HealthProbesTest.java), [#23](https://github.com/clintgalendez/rosterbill/pull/23) |
| Gradle | [Convention plugin](buildSrc/src/main/kotlin/rosterbill.spring-service.gradle.kts), [version catalog](gradle/libs.versions.toml) |

## Trade-offs

The reasoning is in [docs/decisions](docs/decisions). In short:

- **Two services cost more than one.** A single application would be simpler for a small team. The
  split is there because approvals must work when billing is down, and to show how to do it safely.
- **At-least-once delivery.** Events can repeat and arrive out of order, so billing is built to accept
  both.
- **A shared signing secret** instead of an identity provider keeps the project small. Both services
  must then protect the secret, and a token cannot be revoked early.
- **Fixed rules.** Night hours (22:00 to 06:00) and the overtime threshold (8 hours a shift) are the
  same for every client.
- **No user interface.** Swagger UI covers trying it out.

## What I would build next

- A way to send dead-lettered events again once their cause is fixed
- Night hours and overtime rules per client
- Tokens signed with a key pair, or an identity provider
- Traces across both services with OpenTelemetry
- Invoices as PDF

## Contributing and licence

See [CONTRIBUTING.md](CONTRIBUTING.md) and [CHANGELOG.md](CHANGELOG.md). Released under the
[MIT License](LICENSE).
