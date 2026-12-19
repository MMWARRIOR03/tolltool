# Project backlog

This is the tracked phase-level backlog derived from the local remaining-work inventory. Checkboxes represent work still to validate and complete; the detailed inventory is not itself a substitute for tests.

## Phase 1: baseline

- [x] Record build, test and Docker availability in [the baseline](baseline.md).
- [x] Document local configuration, service ports, current test limitations and deployment-file inventory.
- [x] Establish an opt-in, infrastructure-free baseline test command for a limited subset.
- [x] Restore full clean test compilation.
- [x] Establish repeatable unit, Docker-backed and broad functional test commands; record the failing acceptance check.
- [x] Resolve the GPS history authorization mismatch with an ownership check.
- [x] Connect the service-level zone-exit acceptance path to automatic toll transaction creation; verify repeat calculation, concurrent calculation, and rollback/retry.
- [ ] Repair performance-test authentication, registration and device fixtures before using them to measure load.
- [x] Verify startup and health against local infrastructure; document the outcome.
- [x] Verify the PostGIS initialization script with a fresh disposable database volume.
- [x] Verify disposable PostGIS, Redis and RabbitMQ test containers with an infrastructure smoke test.
- [x] Compare the checked-in OpenAPI paths with the running application and document the drift.
- [ ] Reconcile the checked-in OpenAPI document with the generated routes, schemas and security requirements.

## Phase 2: security

- [ ] Validate device credentials, vehicle binding and credential rotation across the full suite and migrated databases.
- [ ] Validate production secret configuration, rate limiting and operational endpoint restrictions in the intended deployment.
- [x] Revoke the current login session's access and refresh tokens on logout; test user and device sessions.
- [x] Restrict account, payment and toll transaction endpoints to their owner or an administrator; test signed-token access.
- [x] Implement mock-backed password recovery with hashed, expiring, single-use tokens and revoke user sessions on password reset or change; test concurrent token use.
- [ ] Replace mock password delivery with a real provider, add token cleanup, and validate deployment configuration.
- [ ] Define retention and cleanup for durable revoked-session records and validate deployment/database failure behavior.
- [ ] Establish trusted administrator provisioning and rotate old signing keys during deployment.
- [ ] Validate V16's known-password sample-account safeguard as part of a complete migration strategy; inspect other sample and weak credentials.

## Phase 3: database

- [ ] Reconcile migrations and entities, test PostGIS setup and establish a safe upgrade path; see [migration recovery](migration-recovery.md).
- [x] Exercise experimental legacy zone, toll, pricing and unambiguous-user conversions on disposable PostGIS databases; retain original mappings and reject data requiring reconciliation.
- [x] Test experimental fresh and exact-V2 migration bundles with a single Flyway history on disposable databases; retain V1/V2 checksums and reject incompatible histories.
- [x] Configure a fresh Flyway chain for Docker, production and an opt-in fresh-local profile; test first-start migration and rejection of existing schemas without history.
- [x] Rehearse a PostgreSQL dump and restore of a disposable V2 database, then migrate the restored copy without modifying the source.
- [x] Inventory the local Hibernate-created database and rehearse V14–V19 on a restored temporary copy, preserving its audit records.
- [ ] Design and validate Flyway adoption for the local Hibernate-created schema without discarding audit records; direct SQL rehearsal is not a migration strategy.
- [ ] Review and validate existing-database upgrades, including schemas beyond V2, ownership and pricing reconciliation, and backup/restore.
- [x] Add and test a one-transaction-per-segment database constraint; V17 deliberately refuses existing duplicates rather than deleting financial records.
- [x] Add database protection and concurrent retry handling for GPS updates that carry a sequence epoch and number.
- [ ] Reconcile existing duplicate transactions and historical GPS records where necessary.
- [ ] Define location retention and archival requirements.

## Phase 4: toll flow

- [x] Connect GPS service zone exits to toll calculation and verify the service-level path.
- [ ] Reconcile existing duplicates and verify all transaction creation paths and event delivery are reliable and idempotent; a database uniqueness constraint has been added and tested.
- [x] Exercise owner-authorized payment processing and history over HTTP for the service-level GPS journey.
- [x] Allow the owner or an administrator to choose a payment method over HTTP before mock toll processing.
- [x] Exercise a local authenticated device-to-toll and owner-authorized mock-payment journey on the fresh Flyway schema.
- [ ] Restore the remaining HTTP-level journey, dynamic pricing and fleet coverage from the outdated workflow tests once those contracts are implemented.
- [ ] Align history summaries and pagination with all requested filters and test edge cases.
- [ ] Verify the full entry-to-transaction flow, including duplicate delivery.

## Phase 5: payments

- [ ] Decide the wallet and gateway accounting model and implement balance handling as applicable.
- [ ] Replace simulated gateway results with a sandbox integration.
- [x] Disable simulated toll payments and top-ups by default and keep raw card number and CVV out of request serialization and `toString`.
- [x] Exercise the service-level GPS-to-mock-payment and refund path with deterministic mock outcomes.
- [x] Serialize competing mock toll-payment requests and reject processing while a transaction is already in progress; a concurrent integration check produced one successful payment.
- [x] Test successful and declined mock top-ups and protect concurrent balance updates from being lost.
- [x] Add durable mock top-up records and per-user request idempotency; test concurrent retries and declined-result replay.
- [ ] Implement safe retries, idempotency, refunds and reconciliation; test failure cases.

## Phase 6: GPS and fraud

- [x] Route batch GPS updates through the same device validation, fraud and journey-processing path as individual updates; focused service and controller tests pass.

- [x] Sum accepted GPS points for the service-level route distance and hold fraud-flagged journeys for review without automatically charging them.
- [x] Hold completed routes with inferred fraud indicators for review and reject direct toll calculation until review.
- [x] Deduplicate matching sequenced GPS retries and reject sequence reuse with changed data; preserve the hold on retried fraud-flagged points.
- [x] Reject detectable sequence gaps within an epoch so missing points can be sent before later points are retried.
- [x] Process out-of-order points within a single-device, single-epoch batch in sequence order and return results in request order.
- [x] Reject contradictory duplicate sequences and sequence/timestamp disagreements in a single-stream batch before processing its points.
- [x] Persist sequenced offline submissions before processing, expose receipt and administrator inspection endpoints, and prevent pending observations from being overtaken by live updates.
- [ ] Complete offline replay handling and verify distance and review behavior for gaps, out-of-order points, boundary cases and device failures.
- [x] Retry buffered offline streams automatically after application restart, without requiring a new device submission.
- [ ] Add audited resolution of held inbox points, retention, and reconciliation for late points after billing; validate resets and cross-epoch gaps with representative devices.
- [x] Add an admin-only, audited review API for completed held routes, with explicit approval or cancellation and idempotent decisions.
- [x] Record the GPS point that caused new route holds and provide administrators paginated, bounded observations for review; older holds without a recorded boundary remain unresolved.
- [ ] Build an operator interface and a safe repair workflow for incomplete or untrusted journeys; tune fraud false positives with representative traces.
- [x] Provide an administrator interface for held-route evidence and decisions, offline review inspection, and a non-billing replacement-point repair preview.
- [ ] Implement audited, persisted repair and billing reconciliation. A replacement must be submitted by the registered device, pass GPS and fraud validation, and receive explicit administrator approval. Record and verify submission provenance; a matching device ID alone does not prove device authentication. Establish a safe process for older holds without an evidence boundary.
- [x] Record authenticated device provenance for new offline inbox submissions and require it for replacement previews. Existing records remain unverified.
- [x] Check preview replacements against surrounding observations and historical fraud context rather than the vehicle's latest history.
- [x] Allow quarantined device-authenticated inbox points to be validated historically and used in a non-billing repair preview without inserting them into live GPS history.
- [ ] Exercise historical evidence validation with representative fraud traces and implement audited application and reconciliation of repairs.
- [ ] Verify fraud listener persistence, duplicate delivery and recovery using representative broker-backed tests; event builders now populate IDs and timestamps.
- [ ] Stabilize boundary transitions and validate fraud rules with representative traces.

## Phase 7: operations and integrations

- [ ] Implement required notifications and GPS privacy/key management.
- [ ] Consolidate retries and dead-letter handling; add delivery metrics and alerts.
- [ ] Validate backups, recovery, retention and performance.
- [ ] Restore broker DLQ, ordering and volume coverage from the outdated messaging tests; current broker tests cover publisher routing only.

## Phase 8: maintainability

- [ ] Split oversized services and organize code by feature incrementally.
- [ ] Consolidate deployment configurations and make CI discoverable after reviewing deployment jobs.
- [ ] Move source-directory documentation and resolve disabled or placeholder artifacts.

## Phase 9: clients

- [ ] Implement and test the ESP32 device, including offline replay.
- [ ] Build the mobile application against a stable backend contract.
- [ ] Run device-to-payment acceptance tests.
