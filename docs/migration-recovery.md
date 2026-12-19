# Database migration recovery

The original migration chain cannot initialize a database. A separate fresh-database chain is assembled during the Maven build and used by the `fresh-local`, `docker` and `production` profiles. Do not use Flyway `repair`, `baseline`, or Hibernate schema update as an upgrade procedure on a database containing valuable data. First back up the database and record its migration history and schema; an upgrade plan must be tested on a restored copy.

## Conflicts found

- V1 creates `toll_zones.zone_id` and its references as strings. V2 inserts values such as `ZONE_001` and pricing rules referencing them.
- V3 attempts to convert the zone primary key to UUID while foreign keys still reference it. It generates new random UUIDs for the zones, but tries to cast the old reference values to UUID. Dropping the constraints alone would therefore not preserve relationships.
- V4 declares `payment_status` and `pricing_type` and creates `toll_transactions` and `pricing_rules` again, although V1 already created objects with those names. Their definitions also differ. Fixing V3 alone cannot make the chain consistent.
- V7 contains MySQL syntax that PostgreSQL rejects. Its proposed vehicle-owner foreign key also assumes owners already exist in the new `users` table; V1–V2 instead contain a separate `user_accounts` table and vehicle links.
- V11 and V12 insert sample accounts with a published password and can overwrite those accounts' password hashes when the migrations run. V16 blocks active sample accounts that still have the exact published hash; it does not address other weak or reused passwords.
- V14–V16 have been tested together on a representative minimal schema baselined at V13. That test is not a validation of V1–V13, an existing production database, or Hibernate schema compatibility.
- V17 adds one transaction per route segment and fails if existing duplicates need reconciliation. It was tested both with a clean schema and with duplicate records; it does not delete or merge financial data.

On an applicable schema, inspect duplicates with `SELECT route_segment_id, COUNT(*) FROM toll_transactions GROUP BY route_segment_id HAVING COUNT(*) > 1;`. Resolve each group with its payment and audit history before attempting V17; do not automatically discard rows.

The scripts in `src/main/resources/db/recovery` are used in the fresh chain, but the existing-database conversion remains **experimental** and is not a deployable upgrade procedure. Existing database tests exercise it only against disposable V1–V2 databases:

- V3 maps legacy zone IDs to stable UUIDs and retains the original IDs. V4 preserves toll amounts and source pricing JSON, and refuses transactions with missing distance or mismatched vehicle references. Migrated pricing rules are held inactive with their original active state recorded, because their semantics need review before billing.
- V7 retains user-account and vehicle-owner mappings and refuses vehicles with missing or multiple account links. It refuses the published V2 sample password hash; replacing that hash does not establish that other passwords are safe. The mapping is an experiment and an operator must verify ownership before any real upgrade.
- V20–V22 add missing dispute tables and align selected legacy column types with the current entities. Zoned timestamps are converted to UTC wall time, and exact source audit decimals are retained separately when their current entity fields use floating point. An operator must confirm the timezone convention and review the retained data.
- Component tests use separate Flyway histories to exercise individual stages. A separate single-history experiment assembles unchanged V1/V2, the recovery scripts and applicable later migrations; it intentionally skips seed migrations V11–V13. It tests an exact V2 schema after the sample passwords have been replaced, and checks the V1/V2 checksums. A separate fresh bundle omits V2 seed data. The application starts against both schemas with Flyway and Hibernate validation enabled. No real database has been upgraded; existing states beyond exact V2, backup/restore, operational reconciliation and deployment still require review and validation.

For inspection only, create a new output directory with `sh scripts/prepare-recovery-chain.sh <new-directory>` for the V2 experiment, or `sh scripts/prepare-recovery-chain.sh --fresh <new-directory>` for the empty-database chain. The script only copies SQL files; it does not connect to a database. It refuses to overwrite an existing output directory. Do not point the fresh bundle at an existing database or use baseline/repair to bypass checksum failures. Maven assembles the fresh classpath chain from the same source files for the `fresh-local`, `docker` and `production` profiles.

A disposable PostgreSQL 15 test also creates a custom-format `pg_dump`, restores it to a separate database, and migrates the restored exact-V2 copy while checking that the source Flyway history is unchanged. This checks the test fixture and that backup format, not an actual deployment's backups, roles, restore procedure, or recovery point objectives.

On 16 December 2026 the local `toll_system` database was inspected read-only. It had no Flyway history, used a Hibernate-shaped schema, and contained five security audit records; the other application tables were empty. A custom-format dump was restored into a separate temporary database on the same local PostgreSQL instance. Applying V14–V19 directly to that copy preserved the five audit records and created the transaction uniqueness constraint and session/recovery tables. The temporary database was removed afterward. This was not a Flyway migration or an application-startup validation and does not establish a safe baseline for this schema. The original database was not migrated. Other deployments may have different data and histories.

With the user's confirmation that local entries are mock data, a separate `toll_system_fresh` database was created and PostGIS enabled. The application started against it with the Docker profile, applied all 18 fresh migrations and returned HTTP 200 from the health endpoint. The original local database was left intact. Fresh databases contain no seeded users, pricing rules or administrators; provision required data separately.

Subsequent migrations add durable mock top-up records (V23), sequenced GPS replay protection (V24), and a default for the retained legacy pricing JSON column (V25). The last prevents inserts from the current pricing entity failing on a fresh migrated schema. Existing legacy JSON values are retained.

V26 adds audited route review decisions. It is included in the fresh chain and the experimental exact-V2 recovery bundle; other existing database histories still require a reviewed upgrade path.

V27 records a foreign key from a newly held route to its hold location. Existing holds remain unlinked because their original boundary cannot be reliably reconstructed. Location retention must account for the reference.

V28 adds the durable offline GPS inbox and a unique device/epoch/sequence identity. It retains GPS payloads and review states; retention, review resolution and the upgrade path for other existing database histories still need operational design.

V29 records whether a new inbox submission used the currently registered device credentials. Existing inbox rows default to unverified; a retry does not change their original provenance.

## Recovery work

1. Inventory each real database using read-only queries. `scripts/inventory-database.sql` records schema metadata and aggregate counts without selecting individual records; counts can take time on large databases. For example, use `psql -X -v ON_ERROR_STOP=1 -f scripts/inventory-database.sql` with the intended connection configured separately. When the history table exists, also inspect `SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;`. Record backups and the application version associated with each database. Inventory output may contain sensitive schema details and should be protected.
2. Define the canonical schema and an explicit mapping from each legacy zone ID to a stable UUID. Update every referencing table using the same mapping, retaining a record that supports reconciliation and rollback. Preserve transactions, pricing rules and account ownership.
3. Design and test separate paths for a fresh database and each existing schema state. Do not rewrite applied migration files without an explicit checksum and upgrade strategy.
4. Run actual Flyway migrations against disposable PostGIS databases populated with representative linked data. Verify row counts, foreign keys, account security, application startup with Hibernate validation, and restoration from backup. Repeat the upgrade to prove its intended idempotency and failure recovery.
5. Provision administrators securely and rotate old signing keys. Review all sample accounts and credentials before exposing the service.

Until these checks pass, existing-database upgrades remain unverified. The local base profile's Hibernate `update` mode is for development only and does not establish a safe migration path.
