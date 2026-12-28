# 7. Java 25, Spring Boot 4.2 and Gradle

Date: 2026-12-28

## Context

The project needs a typed, well-supported stack for web APIs, SQL and messaging, in current versions.

## Decision

- **Java 25**, the current long-term support release.
- **Spring Boot 4.2** with Spring MVC, Security, Data JPA and Spring for Apache Kafka.
- **JPA for entities, plain SQL where SQL is the point:** the outbox, the summary, and creating
  drafts.
- **PostgreSQL 18, Kafka 4 and Redis 8.** Flyway manages the schema, and Hibernate only validates it.
- **Gradle** with one convention plugin for both services, and lock files for every dependency.
- **Error Prone** with warnings as errors, and google-java-format through Spotless.
- **Testcontainers instead of mocks** for PostgreSQL, Kafka and Redis. The behaviour that matters here
  is in those systems: locks, constraints, redelivery and time-outs. Mockito is used once, to make the
  database fail a set number of times.

## Alternatives

- **Maven.** Equally good. Gradle needs less repetition for two services with the same setup.
- **RabbitMQ.** Would work. Kafka keeps events after they are read, so billing could be rebuilt from
  them within the retention period.
- **H2 for tests.** Has no exclusion constraints or `SKIP LOCKED`, so the important tests could not
  run.

## Consequences

Tests need Docker. A full run takes well under a minute on a laptop once the images are there.
