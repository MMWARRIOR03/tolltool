# Database migration recovery

The existing migration chain is not ready for deployment. Do not use Flyway `repair`, `baseline`, or Hibernate schema update as an upgrade procedure on a database containing valuable data. First back up the database and record its migration history and schema; an upgrade plan must be tested on a restored copy.

## Conflicts found

- V1 creates `toll_zones.zone_id` and its references as strings. V2 inserts values such as `ZONE_001` and pricing rules referencing them.
- V3 attempts to convert the zone primary key to UUID while foreign keys still reference it. It generates new random UUIDs for the zones, but tries to cast the old reference values to UUID. Dropping the constraints alone would therefore not preserve relationships.
- V4 declares `payment_status` and `pricing_type` and creates `toll_transactions` and `pricing_rules` again, although V1 already created objects with those names. Their definitions also differ. Fixing V3 alone cannot make the chain consistent.
- V11 and V12 insert sample accounts with a published password and can overwrite those accounts' password hashes when the migrations run. V16 blocks active sample accounts that still have the exact published hash; it does not address other weak or reused passwords.
- V14–V16 have been tested together on a representative minimal schema baselined at V13. That test is not a validation of V1–V13, an existing production database, or Hibernate schema compatibility.

## Recovery work

1. Inventory each real database using read-only queries, including `SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;` when that table exists. Record backups and the application version associated with each database.
2. Define the canonical schema and an explicit mapping from each legacy zone ID to a stable UUID. Update every referencing table using the same mapping, retaining a record that supports reconciliation and rollback. Preserve transactions, pricing rules and account ownership.
3. Design and test separate paths for a fresh database and each existing schema state. Do not rewrite applied migration files without an explicit checksum and upgrade strategy.
4. Run actual Flyway migrations against disposable PostGIS databases populated with representative linked data. Verify row counts, foreign keys, account security, application startup with Hibernate validation, and restoration from backup. Repeat the upgrade to prove its intended idempotency and failure recovery.
5. Provision administrators securely and rotate old signing keys. Review all sample accounts and credentials before exposing the service.

Until these checks pass, production and Docker profiles that enable Flyway remain unverified. The local base profile's Hibernate `update` mode is for development only and does not establish a safe migration path.
