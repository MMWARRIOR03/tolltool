# Development baseline

Recorded 15 December 2026 from the repository on macOS, Java 17.0.13 and Maven 3.9.11. Commands were run offline using the existing Maven cache. These results describe this checkout and environment, not a CI run.

## Build and tests

| Check | Result |
| --- | --- |
| `mvn -o clean test -Pbaseline-unit` | Passed: 177 entity and selected service tests, including JWT authentication and event publishing; this is a limited subset. |
| `mvn -o clean test-compile` | Passed: all main and test sources compiled. |
| `mvn -o clean -Dmaven.test.skip=true package` | Passed; test sources were neither compiled nor run. |
| `mvn -o test -Pintegration-infrastructure -Dapi.version=1.44` | Passed: 29 infrastructure, database, repository and RabbitMQ routing tests against disposable containers. Docker Desktop socket was specified with `DOCKER_HOST`. |
| Broad functional run (excluding load test) | 446 tests: 1 failure, 0 errors, 0 skipped. The later ownership regression checks passed separately. Used isolated services and disabled Flyway; command is in README. |
| Local Docker services | PostgreSQL, Redis and RabbitMQ started and reported healthy using elevated access to the Docker socket. |
| Application startup | Started with base profile; `/actuator/health` returned HTTP 200. On first attempt PostGIS was missing and Hibernate logged schema errors; PostGIS was enabled in the new local database and a first-initialization script was added. Functional tests reveal additional behavior and configuration failures. |

The initial build had stale compiled output and outdated test sources; a clean test compilation now succeeds. The database and RabbitMQ tests were rewritten against current APIs and run against disposable containers. The publisher tests passed with a mocked RabbitTemplate and a local Spring context. A separate acceptance test drives GPS updates through the real Spring service: a route segment completes, but the expected automatic toll transaction is absent. The assertion remains enabled and fails until the workflow is implemented. This service-level check does not cover HTTP authentication or actual payment processing.

The opt-in `baseline-unit` Maven profile compiles and runs only the entity tests and selected GPS validation, payment, toll calculation, fraud, JWT authentication, messaging and mocked external authentication service tests. The profile uses Mockito’s subclass mock maker to avoid inline JVM attachment; final classes and methods cannot be mocked with this profile. It does not fix or represent the whole suite. Use `clean` when switching profiles. Other test categories are not yet fully separated in Maven: `mvn test` compiles all test sources, and the POM does not configure a separate Failsafe integration-test execution. Some tests use Mockito without a Spring context; others use `@SpringBootTest`, database slices or Testcontainers. The shared Testcontainers base now provisions PostGIS, RabbitMQ and Redis with mapped ports. Application-level tests use Hibernate create-drop and disable Flyway; this does not validate migrations. The current Docker daemon returned HTTP 400 to the default Testcontainers client API; specifying `-Dapi.version=1.44` allowed the infrastructure smoke test to run. The performance test also uses an outdated vehicle registration endpoint and invalid registration data, and its GPS requests lack the required device ID; it needs a broader fixture update before it can provide meaningful results.

## Configuration and infrastructure inventory

- `docker-compose.yml`: local PostGIS, Redis and RabbitMQ; PostgreSQL is mapped to host port 5433. Its `./init-scripts` mount enables PostGIS on first database initialization. Optional monitoring services use the `monitoring` profile.
- `database/init-scripts/01-init-database.sql`: mounted by the two root production Compose variants, not by the root local Compose file.
- `docker-compose.prod.yml`: uses root `Dockerfile` and the `production,docker` profiles.
- `docker-compose.production.yml`: uses `Dockerfile.production` and the `production` profile.
- `infrastructure/docker/docker-compose.prod.yml`: references `infrastructure/docker/Dockerfile` and an initialization mount. Relative paths need verification from the Compose file's directory before use.
- `k8s/` and `infrastructure/kubernetes/`: parallel Kubernetes manifests; their intended relationship is not established.
- `infrastructure/ci-cd/github-actions.yml`: a CI/CD candidate, not automatically discovered as a GitHub Actions workflow at its present path. It includes deployment jobs; review their conditions and secrets before enabling it.

The base profile disables Flyway and uses Hibernate `update`. The dev profile uses `create-drop`; production and Docker profiles enable Flyway and use `validate`. A manual check on a disposable PostGIS database applied V1 and V2; V3 failed because route_segments.toll_zone_id is VARCHAR while the referenced zone ID is UUID. This was a SQL check, not a complete Flyway run. The migrations require reconciliation before production configurations can be assumed to start successfully. Profile-specific files no longer set `spring.profiles.active`; select profiles from the environment or command line. The base profile requires `JWT_SECRET`.

## Remaining baseline work

1. Resolve remaining functional test failures and establish acceptance and performance test commands.
2. Review the remaining startup and monitoring warnings. The PostGIS initialization script was verified on a fresh disposable container.
3. Reconcile and test database initialization and migrations before selecting a production deployment path.
4. Validate the OpenAPI document and local setup against the running application.

## API documentation check

After upgrading Springdoc for Spring Boot 3.5, `/v3/api-docs` returned a generated document. On this checkout it contained 206 paths; the checked-in `openapi-spec.yaml` contains seven paths under a different versioned server base and does not match the runtime paths. Counts describe this run and do not validate request schemas or authorization.

## Broad functional run: remaining failure

On 16 December, after the security changes, the isolated broad run (excluding `SystemScalabilityTest`, with Flyway disabled) ran 452 tests with one failure and no errors: the same missing automatic toll transaction described below. A focused security run passed 77 tests, including device enrollment and rotation, authorization, and concurrent Redis rate limiting. The limited baseline-unit selection passed 188 tests. These checks do not validate the production migration or deployment path.

The latest broad run on 15 December 2026 excluded `SystemScalabilityTest`, used isolated services and disabled Flyway. It ran 446 tests with one failure and no errors: a completed route segment does not automatically create a toll transaction. The service-level acceptance assertion remains enabled; it does not cover HTTP authentication or real payment processing.

The earlier GPS history authorization mismatch was addressed by permitting USER access only when the requested vehicle belongs to that user. Subsequent freshly compiled controller and signed-token integration checks passed for owners, other users, administrators and an unexpected principal type. The broad run preceded two of those added regression cases.

The performance suite remains unfinished: its registration endpoint, authentication and device fixtures need updating before load results can be interpreted. The previous broad run was stopped when a load test waited for a latch that could not complete after registration failed; the fixture now fails early in that situation and shuts down its executor. Subsequent security work replaced placeholder device validation with per-device secrets and vehicle binding; see the README for deployment and client changes. The migrations are not covered by the passing integration suite.
