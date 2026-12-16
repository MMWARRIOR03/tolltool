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
- **`dev`:** Flyway disabled and Hibernate `create-drop`, which can delete schema data.
- **`docker` and `production`:** Flyway enabled and Hibernate `validate`; configuration uses environment variables. Migration consistency and startup remain to be verified.
- **`staging`:** Hibernate `validate` and environment-provided JWT secret; see its configuration for overrides.

See `src/main/resources/application*.properties` for the full configuration. The `dev` profile includes a local-only signing key and verbose logging; do not use it in production.

## Tests and build

```bash
mvn clean test -Pbaseline-unit         # infrastructure-free entity and selected service tests
mvn clean test -Pintegration-infrastructure -Dapi.version=1.44  # Docker-backed infrastructure and repository tests
mvn clean test -Pintegration-infrastructure -Dapi.version=1.44 -Dtest=TollCollectionWorkflowIntegrationTest  # known failing acceptance check
mvn clean test                         # full suite; includes known failing acceptance and performance tests
mvn -Dmaven.test.skip=true package      # package main code, without compiling or running tests
```

The `baseline-unit` profile is a deliberately limited selection, not the full unit suite. It uses Mockito’s subclass mock maker for this profile only, so it cannot mock final classes or methods. Use `clean` when switching profiles to remove stale test classes. The full test sources now compile. The full suite still contains failing tests, including an acceptance test showing that a completed trip does not automatically create a toll transaction. Performance tests also need updated authentication and request fixtures. The infrastructure profile starts disposable PostGIS, Redis and RabbitMQ containers and runs repository and broker-routing tests; on macOS, set `DOCKER_HOST` to your Docker Desktop socket if Testcontainers cannot find it. Some other tests use Spring contexts or Testcontainers and need external services or Docker; test names alone do not reliably distinguish unit from integration tests. See [the baseline](docs/baseline.md) for the observed failures and requirements. `mvn verify` is not currently a separately configured integration-test suite.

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

Wait for the services to initialize before running Maven. This run excludes the currently broken load test, disables migrations and is expected to report the known functional failures; it is not a production-readiness check. Testcontainers also starts separate disposable containers for some tests.

## API

The checked-in [OpenAPI specification](openapi-spec.yaml) is outdated: its seven versioned paths do not match the application’s generated paths. Use `http://localhost:8080/v3/api-docs` for the generated document while the app is running; review it before relying on individual contracts. Examples of controller mappings include:

- `POST /api/gps/location` — submit a location update.
- `POST /api/toll/calculate` — request toll calculation.
- `POST /api/payments/process/{transactionId}` — request payment processing.

Authorization and request bodies are defined in the controllers and security configuration. Payment outcomes and other integrations currently include simulations.

### Security and device enrollment

The current security changes alter existing client and deployment contracts:

- Supply a strong `JWT_SECRET` through the environment. Rotate any previously used signing key when upgrading: existing signed tokens otherwise remain valid until they expire, including tokens issued under earlier administrator rules. Individual token revocation is not implemented.
- Administrator access is granted only by the database `is_admin` flag, not by an email domain or user ID. Existing administrators are not automatically promoted. Migrations V11 and V12 contain sample accounts with a published password; do not promote those accounts or deploy them with that password. After the schema has been safely migrated, a trusted operator must explicitly provision a securely created user, for example `UPDATE users SET is_admin = TRUE WHERE user_id = '<trusted-user-id>';`. Protect database access and choose the user ID carefully.
- An administrator registers a device using `POST /api/admin/vehicles/device/register` with `vehicleId`, `deviceId`, a 15-digit `deviceImei`, and `deviceSecret`. Generate a unique secret with `openssl rand -hex 32` and transfer it securely to the device. Authentication now uses a JSON body containing `vehicleId`, `deviceId`, and `deviceSecret` at `POST /api/auth/device`. Send the resulting access token as a Bearer token for GPS requests. Existing devices need to be enrolled with a secret; re-enrollment rotates the credential and invalidates the old device tokens for GPS and refresh.
- Logout and password recovery return HTTP 501 because token revocation and recovery are not implemented. The authentication rate limiter fails closed if Redis is unavailable; other rate-limited endpoints currently fail open. Client IP is taken from the direct connection, so deployments behind a proxy must account for shared proxy addresses.

The device and administrator fields require migrations V14 and V15; V16 blocks active sample accounts still using the original published password hash. The earlier V3 migration currently fails on a fresh database, and V4 has additional conflicts, so the production migration path must be repaired and tested before deployment. See [migration recovery](docs/migration-recovery.md). The local Hibernate-update setup does not verify Flyway. Existing clients using query-string device authentication must be updated.

## Deployment files

The root `docker-compose.yml` describes local dependencies. The root `docker-compose.prod.yml`, `docker-compose.production.yml`, and `infrastructure/docker/docker-compose.prod.yml` are separate deployment candidates with different Dockerfiles and settings; none has been validated as the canonical deployment. Kubernetes manifests likewise exist in both `k8s/` and `infrastructure/kubernetes/`. The GitHub Actions file under `infrastructure/ci-cd/` is not in GitHub's workflow discovery directory. See [the baseline](docs/baseline.md) before selecting or consolidating these files.
