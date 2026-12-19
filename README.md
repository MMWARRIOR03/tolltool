# GPS-based toll system

A Spring Boot prototype for GPS-based toll calculation, vehicle management and payment processing. The core automated toll-to-payment flow and several integrations are unfinished; see [the project backlog](docs/backlog.md) and [baseline](docs/baseline.md) before using it beyond local development.

## Prerequisites

- Java 17 and Maven 3.9 (or the Maven wrapper, which may need network access on first use).
- Docker and Docker Compose with a running Docker daemon for PostgreSQL/PostGIS, Redis and RabbitMQ.

## Local setup

The following uses the **base configuration**, with no Spring profile explicitly enabled. It is a local development setup, not a production deployment. Startup has been checked against a local database; known schema and integration-test issues are recorded in the baseline.

```bash
# Start the dependencies defined in the root compose file.
docker compose up -d postgres redis rabbitmq
docker compose ps

# Configure a local signing key (persist it across restarts if tokens need to remain valid).
export JWT_SECRET="$(openssl rand -base64 48)"

# Build the application without compiling tests.
mvn -Dmaven.test.skip=true package

# Run with the base configuration.
mvn spring-boot:run
```

The base configuration connects to PostgreSQL at `localhost:5433`, Redis at `localhost:6379`, and RabbitMQ at `localhost:5672`. The application listens on port `8080`. Check `http://localhost:8080/actuator/health` after startup. RabbitMQ's local management UI is at `http://localhost:15672` (the Compose development credentials are `guest` / `guest`).

The root Compose file mounts `./init-scripts`, which enables PostGIS when a new database volume is first initialized. Existing volumes do not rerun initialization scripts; if PostGIS is missing, run `docker compose exec -T postgres psql -U toll_user -d toll_system -c "CREATE EXTENSION IF NOT EXISTS postgis;"`. The local Compose file does not mount `database/init-scripts`. The base application configuration disables Flyway and sets Hibernate `ddl-auto=update`; it does **not** automatically create the schema using Flyway. Do not point this configuration at a valuable database. Named Docker volumes persist after containers stop.

### Profiles

- **Base (no profile):** local service addresses above; requires `JWT_SECRET`; Flyway disabled; Hibernate `update`.
- **`fresh-local`:** uses the separate `toll_system_fresh` local database, Flyway and Hibernate `validate`. Create that database and enable PostGIS before first use. Set `JWT_SECRET` and run `mvn spring-boot:run -Dspring-boot.run.profiles=fresh-local`. The fresh schema has no sample users or administrators.
- **`dev`:** Flyway disabled and Hibernate `create-drop`, which can delete schema data.
- **`docker` and `production`:** use the fresh Flyway chain and Hibernate `validate`; an existing schema without compatible migration history will be rejected. The Docker profile has been tested against a fresh database; deployment configuration still needs environment-specific validation.
- **`staging`:** Hibernate `validate` and environment-provided JWT secret; see its configuration for overrides.

See `src/main/resources/application*.properties` for the full configuration. The `dev` profile includes a local-only signing key and verbose logging; do not use it in production.

For a new local installation using `fresh-local`, start the Compose services and create the separate database once:

```bash
docker compose up -d postgres redis rabbitmq
docker compose exec postgres createdb -U toll_user toll_system_fresh
docker compose exec postgres psql -U toll_user -d toll_system_fresh -c 'CREATE EXTENSION postgis'
export JWT_SECRET="$(openssl rand -base64 48)"
mvn spring-boot:run -Dspring-boot.run.profiles=fresh-local
```

Skip database creation if `toll_system_fresh` already exists. Retain a securely stored signing secret across restarts if tokens need to remain valid; generating a new secret invalidates existing tokens. Fresh databases have no seeded accounts or toll configuration.

## Tests and build

```bash
mvn clean test -Pbaseline-unit         # infrastructure-free entity and selected service tests
mvn clean test -Pintegration-infrastructure -Dapi.version=1.44  # Docker-backed infrastructure and repository tests
mvn clean test -Pintegration-infrastructure -Dapi.version=1.44 -Dtest=TollCollectionWorkflowIntegrationTest  # service-level GPS-to-toll check
mvn clean test                         # full suite; includes unfinished performance tests
mvn -Dmaven.test.skip=true package      # package main code, without compiling or running tests
```

The `baseline-unit` profile is a deliberately limited selection, not the full unit suite. It uses Mockito’s subclass mock maker for this profile only, so it cannot mock final classes or methods. Use `clean` when switching profiles to remove stale test classes. The service-level GPS-to-toll acceptance check now passes, including repeat calculation and rollback/retry; it does not exercise HTTP device authentication or actual payment. Performance tests still need updated authentication and request fixtures. The infrastructure profile starts disposable PostGIS, Redis and RabbitMQ containers and runs repository and broker-routing tests; on macOS, set `DOCKER_HOST` to your Docker Desktop socket if Testcontainers cannot find it. Some other tests use Spring contexts or Testcontainers and need external services or Docker; test names alone do not reliably distinguish unit from integration tests. See [the baseline](docs/baseline.md) for the observed failures and requirements. `mvn verify` is not currently a separately configured integration-test suite.

### Full functional test dependencies

Some existing functional tests delete database records. Use the isolated test services, not the development database, for the broad run:

```bash
docker compose -p toll-test -f docker-compose.test.yml up -d
mvn clean test -Dapi.version=1.44 '-Dtest=*,!SystemScalabilityTest' \
  -Dspring.datasource.url=jdbc:postgresql://localhost:55433/toll_test \
  -Dspring.datasource.username=toll_test -Dspring.datasource.password=toll_test \
  -Dspring.data.redis.port=56379 -Dspring.rabbitmq.port=55672 \
  -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=update
# Remove only the isolated test containers and their disposable volumes:
docker compose -p toll-test -f docker-compose.test.yml down -v
```

Wait for the services to initialize before running Maven. This run excludes the currently broken load test and disables migrations; it is not a production-readiness check. Testcontainers also starts separate disposable containers for some tests.

## API

The checked-in [OpenAPI specification](openapi-spec.yaml) is outdated: its seven versioned paths do not match the application’s generated paths. Use `http://localhost:8080/v3/api-docs` for the generated document while the app is running; review it before relying on individual contracts. Examples of controller mappings include:

- `POST /api/gps/location` — submit a location update.
- `POST /api/toll/calculate` — request toll calculation.
- `POST /api/payments/process/{transactionId}` — request payment processing.

Authorization and request bodies are defined in the controllers and security configuration. Payment outcomes and other integrations currently include simulations.

### Security and device enrollment

The current security changes alter existing client and deployment contracts:

- Supply a strong `JWT_SECRET` through the environment. Rotate any previously used signing key when upgrading: existing signed tokens otherwise remain valid until they expire, including tokens issued under earlier administrator rules.
- Administrator access is granted only by the database `is_admin` flag, not by an email domain or user ID. Existing administrators are not automatically promoted. Migrations V11 and V12 contain sample accounts with a published password; do not promote those accounts or deploy them with that password. After the schema has been safely migrated, a trusted operator must explicitly provision a securely created user, for example `UPDATE users SET is_admin = TRUE WHERE user_id = '<trusted-user-id>';`. Protect database access and choose the user ID carefully.
- An administrator registers a device using `POST /api/admin/vehicles/device/register` with `vehicleId`, `deviceId`, a 15-digit `deviceImei`, and `deviceSecret`. Generate a unique secret with `openssl rand -hex 32` and transfer it securely to the device. Authentication now uses a JSON body containing `vehicleId`, `deviceId`, and `deviceSecret` at `POST /api/auth/device`. Send the resulting access token as a Bearer token for GPS requests. Existing devices need to be enrolled with a secret; re-enrollment rotates the credential and invalidates the old device tokens for GPS and refresh.
- Logout revokes the current session's access and refresh tokens using the database; other login sessions remain active. Password change or reset revokes all user sessions. Checking a bearer token requires the revocation database to be available. Tokens issued before session IDs were introduced must be replaced by signing in again. The authentication rate limiter fails closed if Redis is unavailable; other rate-limited endpoints currently fail open. Client IP is taken from the direct connection, so deployments behind a proxy must account for shared proxy addresses.

The device and administrator fields require migrations V14 and V15; V17 enforces one toll transaction per segment, and V18–V19 support session revocation and password recovery. The fresh chain avoids conflicting legacy migrations and sample accounts. Existing databases require a separate reviewed migration strategy; see [migration recovery](docs/migration-recovery.md). The base Hibernate-update setup does not verify Flyway. Existing clients using query-string device authentication must be updated.

Toll payments, refunds and account top-ups currently use mocks and are disabled by default. `app.payment.simulation-enabled=true` enables them for isolated testing only; `app.payment.mock-outcome` selects `SUCCESS` (the default) or `DECLINED`. They do not connect a real gateway and must not be used for real funds. GPS toll distance sums accepted points, while fraud-flagged points and routes with fraud indicators are held for review rather than automatically charged. Batch points use the individual GPS processing pipeline and are processed separately, so a batch can be partially successful.

For safe retries of a GPS point, provide both `sequenceEpoch` (a UUID) and a non-negative `sequenceNumber`. The device must persist the epoch and each point's number with its offline buffer, and reuse them for every retry. A new epoch starts at sequence 0 or 1; subsequent points must increase by one. A detectable gap is rejected until missing points are sent. Use a new epoch when resetting the sequence counter. For the same vehicle and device, the same epoch and sequence return the original point; reusing them with different GPS data is rejected. A batch containing only one vehicle, device and sequence epoch is processed in sequence order even if its points arrive out of order; responses stay in the original request order. Such a batch is rejected before processing if it contains conflicting points with the same sequence or timestamps that disagree with sequence order. Mixed or unsequenced batches are processed in request order. New points older than the last accepted point are still rejected, even if their sequence is new; batches are not durable queues. Requests without either field continue to use the existing non-deduplicated behavior. A new epoch cannot prove whether points from an earlier epoch were lost.

For a single-stream sequenced batch, processing stops at the first failed point; later points are reported as not processed and can be retried after the failure is resolved. Earlier successful points remain committed.

Sequenced timestamps must advance relative to the previous sequenced point even when that previous point was held for fraud review. Replaying the same point with the same identity remains allowed.

Mock top-up requests require an `idempotencyKey` in the JSON body. Generate a new key for each intended top-up and reuse it when retrying that same request. A repeated key for the same user returns the recorded result; changing its amount or payment method is rejected. A declined result is also recorded, so use a new key for a new attempt. For example: `{"amount":25.00,"paymentMethod":"UPI","upiId":"test@example.com","idempotencyKey":"c83fb166-8cdb-4fe3-9ce9-f66dd1f80001"}`. This protection covers the mock flow, not external payment gateway idempotency or reconciliation.

To process a mock toll payment, the vehicle owner or an administrator first sends `PUT /api/payments/transaction/{transactionId}/method` with `{"paymentMethod":"UPI"}`, then calls `POST /api/payments/process/{transactionId}`. Payment methods can only be changed while the transaction is pending or failed. Reconciliation and safe external gateway retries remain unfinished.

Administrators can list held routes with `GET /api/admin/route-reviews`, retrieve a decision with `GET /api/admin/route-reviews/{segmentId}`, and submit `POST /api/admin/route-reviews/{segmentId}/approve` or `/cancel` with a JSON `reason`. Approval is limited to completed routes with a positive distance and trusted GPS points; routes held for untrusted or incomplete GPS cannot be approved for billing. An approval records the administrator, reason, original fraud flags and distance, and creates a toll transaction without taking a payment. Cancellation creates no toll. Repeating the same decision returns its original result; a conflicting decision is rejected. The operator interface is available at `/operator/` and requires an administrator login for its API calls.

For newly held routes, `GET /api/admin/route-reviews/{segmentId}/evidence` returns a paginated set of that vehicle's GPS observations from route entry through the recorded hold point. These are observations within a time window and may also be relevant to overlapping routes; the response is evidence for review, not an automatic correction. Older held routes without a recorded hold point return a conflict response instead of inferring a boundary. The hold point is retained by a database reference, so future location-retention procedures must account for it.

The durable replay endpoint `POST /api/gps/replay/inbox` accepts authenticated, sequenced device points and returns a receipt; `GET /api/gps/replay/inbox/{id}` checks its state. It stores a point before attempting processing, drains available points in sequence order, and holds late, conflicting or untrusted observations for review. Outstanding observations can prevent live GPS processing from overtaking them. A scheduled worker also retries buffered streams after a restart (defaults: 60-second initial delay and 60 seconds between passes; configurable with `app.gps.replay.initial-delay-ms` and `app.gps.replay.retry-delay-ms`). Gaps and review holds remain blocked until addressed. Device credential rotation can put buffered points into review. An administrator can inspect review items at `/api/admin/offline-gps` and in the operator interface, but there is no resolution action yet. A new epoch cannot prove that the previous epoch had no missing points. The inbox retains precise location data and currently has no retention or cleanup policy.

For an untrusted held route with a recorded boundary, the operator interface can list candidate observations and request a non-billing repair preview. A device may submit a historical point to the offline inbox; if it is held, an administrator can request `GET /api/admin/offline-gps/{id}/historical-validation` or use the corresponding operator-screen action. The checks require a currently registered, authenticated device and reliable accepted observations on both sides, and do not modify the GPS stream. A preview may reference that inbox ID as a replacement for an untrusted location at the same timestamp, or a qualifying already accepted point. Existing inbox records and administrator-submitted records do not gain device-authenticated status on retry. The preview also requires a valid exit and a consistent route. It does not save a repair, approve a journey, or create a toll. Explicit administrator approval, an audited repair, and billing reconciliation remain to be completed. Older holds without a boundary cannot be repaired by this preview.

For an older hold without a recorded boundary, an administrator can inspect candidate observations and external records without treating a guessed boundary as fact. If the evidence supports cancelling the journey, record the reason using the existing cancellation action; it creates no toll and refuses a journey that already has a transaction. Otherwise retain the hold for manual reconciliation. Do not infer a boundary or approve it for billing solely from the candidate list.

Until a reviewed retention period and archival procedure exist, retain inbox payloads, review decisions and referenced observations, including processed points. Do not delete unresolved evidence or records referenced by held journeys. This is a conservative development retention policy, not an automated cleanup mechanism or a production privacy policy.

### Mock password recovery

The `dev` profile enables mock payment and password-reset delivery; it also uses Hibernate `create-drop` and can delete schema data. To enable the mocks explicitly in another local-only setup, set `APP_PASSWORD_RESET_MOCK_ENABLED=true` and `APP_PAYMENT_SIMULATION_ENABLED=true`. No real email is sent.

1. Call `POST /api/auth/forgot-password?email=<email>`. The response does not disclose whether an account exists.
2. With an administrator bearer token, retrieve the in-memory mock token from `GET /api/admin/testing/password-reset-token?email=<email>`. This testing endpoint exists only while mock delivery is enabled and must not be exposed for real users.
3. Send `POST /api/auth/reset-password` with a JSON body containing `token` and `newPassword`. Tokens expire after 15 minutes, are stored as hashes and can be used once. A successful reset invalidates all existing user sessions.

The authenticated `POST /api/auth/change-password` endpoint also takes a JSON body with `currentPassword` and `newPassword` and invalidates all user sessions. A real delivery provider, token cleanup and a complete production migration remain outstanding.

## Deployment files

The root `docker-compose.yml` describes local dependencies. The root `docker-compose.prod.yml`, `docker-compose.production.yml`, and `infrastructure/docker/docker-compose.prod.yml` are separate deployment candidates with different Dockerfiles and settings; none has been validated as the canonical deployment. Kubernetes manifests likewise exist in both `k8s/` and `infrastructure/kubernetes/`. The GitHub Actions file under `infrastructure/ci-cd/` is not in GitHub's workflow discovery directory. See [the baseline](docs/baseline.md) before selecting or consolidating these files.
