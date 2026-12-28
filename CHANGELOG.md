# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org).

## [1.0.0] - 2026-12-28

### Added

- Shifts split into day, night and overtime minutes, correct across midnight and clock changes.
- API to submit, list, approve and reject shifts, with overlaps prevented by the database.
- Sign-in with short-lived tokens, and roles enforced in both services.
- Approved shifts published to Kafka through a transactional outbox.
- Billing that prices each shift once, builds monthly invoices, and carries late shifts forward.
- API to review and issue invoices, manage rates, and read a cached yearly summary.
- JSON logs with one event ID across both services, Prometheus metrics, and health probes.
- Local stack with Docker Compose, demo data and API documentation.
- Kubernetes manifests, deployed to kind in CI.
- Measured indexes for the most frequent queries.

[1.0.0]: https://github.com/clintgalendez/rosterbill/releases/tag/v1.0.0
