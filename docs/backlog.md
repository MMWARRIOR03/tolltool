# Project backlog

This is the tracked phase-level backlog derived from the local remaining-work inventory. Checkboxes represent work still to validate and complete; the detailed inventory is not itself a substitute for tests.

## Phase 1: baseline

- [x] Record build, test and Docker availability in [the baseline](baseline.md).
- [x] Document local configuration, service ports, current test limitations and deployment-file inventory.
- [x] Establish an opt-in, infrastructure-free baseline test command for a limited subset.
- [x] Restore full clean test compilation.
- [x] Establish repeatable unit, Docker-backed and broad functional test commands; record the failing acceptance check.
- [x] Resolve the GPS history authorization mismatch with an ownership check.
- [ ] Resolve the remaining broad functional failure: automatic toll transaction creation.
- [ ] Repair performance-test authentication, registration and device fixtures before using them to measure load.
- [x] Verify startup and health against local infrastructure; document the outcome.
- [x] Verify the PostGIS initialization script with a fresh disposable database volume.
- [x] Verify disposable PostGIS, Redis and RabbitMQ test containers with an infrastructure smoke test.
- [x] Compare the checked-in OpenAPI paths with the running application and document the drift.
- [ ] Reconcile the checked-in OpenAPI document with the generated routes, schemas and security requirements.

## Phase 2: security

- [ ] Validate device credentials, vehicle binding and credential rotation across the full suite and migrated databases.
- [ ] Validate production secret configuration, rate limiting and operational endpoint restrictions in the intended deployment.
- [ ] Implement token revocation and password recovery; the incomplete endpoints currently return HTTP 501.
- [ ] Establish trusted administrator provisioning and rotate old signing keys during deployment.
- [ ] Validate V16's known-password sample-account safeguard as part of a complete migration strategy; inspect other sample and weak credentials.

## Phase 3: database

- [ ] Reconcile migrations and entities, test PostGIS setup and establish a safe upgrade path; see [migration recovery](migration-recovery.md).
- [ ] Add database constraints for transaction and GPS update deduplication.
- [ ] Define location retention and archival requirements.

## Phase 4: toll flow

- [ ] Connect zone exits to toll calculation using one clearly defined processing path.
- [ ] Ensure transaction creation and event delivery are reliable and idempotent.
- [ ] Restore HTTP-level journey, dynamic pricing, fleet and payment workflow coverage from the outdated workflow tests once those contracts are implemented.
- [ ] Verify the full entry-to-transaction flow, including duplicate delivery.

## Phase 5: payments

- [ ] Decide the wallet and gateway accounting model and implement balance handling as applicable.
- [ ] Replace simulated gateway results with a sandbox integration.
- [ ] Implement safe retries, idempotency, refunds and reconciliation; test failure cases.

## Phase 6: GPS and fraud

- [ ] Calculate travelled distance from valid points and deduplicate offline replays.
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
