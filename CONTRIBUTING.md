# Contributing

## Set up

You need Docker and JDK 25. If Gradle finds no JDK 25, it downloads one.

```sh
make up      # build and start everything with demo data
make test    # formatting, static analysis and all tests
make format  # fix formatting
make help    # everything else
```

## Make a change

1. Start from an issue. Open one if there is none.
2. Branch from `main`, for example `feat/12-short-description`.
3. Write commits as [Conventional Commits](https://www.conventionalcommits.org), such as
   `fix(billing): round each line once`.
4. Open a pull request that says what changed, why, and how you tested it. Add `Closes #12`.
5. CI has to pass. Pull requests are squashed when merged.

## What to keep in mind

- **Tests run against real PostgreSQL, Kafka and Redis.** Tests share one database, so create your own
  rows with `TestData` and do not depend on a table being empty.
- **Never edit a migration that has been released.** Add a new one.
- **The event format is a contract.** `contracts/shift-approved.json` may gain fields. Renaming or
  removing one breaks consumers that are already running.
- **Changing a dependency?** Update the lock files as well:
  `./gradlew :timesheet-service:dependencies :billing-service:dependencies --write-locks`
- **Record decisions** that would be expensive to reverse in `docs/decisions/`.
- **Use invented data only**, in tests and in the demo.
