package com.example.tollTool.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Proves a V2-only upgrade using one Flyway history; not a deployment procedure. */
@Testcontainers
class SingleHistoryRecoveryIntegrationTest {
    @Container
    PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:15-3.3").asCompatibleSubstituteFor("postgres"))
            .withInitScript("postgis-init.sql");

    @TempDir Path tempDirectory;

    @Test
    void upgradesExactV2WithOneHistoryAndStartsTheApplication() throws Exception {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target("2").load().migrate();
        String replacementHash = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("LocalTest3!");
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var update = connection.prepareStatement("UPDATE user_accounts SET password_hash=?")) {
            update.setString(1, replacementHash);
            update.executeUpdate();
            statement.execute("INSERT INTO route_segments (segment_id, vehicle_id, toll_zone_id, entry_point, entry_time, distance_km, status) "
                    + "VALUES ('00000000-0000-0000-0000-000000000010', 'VEH_001', 'ZONE_001', "
                    + "ST_SetSRID(ST_MakePoint(73.05, 19.05), 4326), CURRENT_TIMESTAMP, 10.500, 'COMPLETED')");
            statement.execute("INSERT INTO toll_transactions (transaction_id, vehicle_id, segment_id, base_amount, final_amount, pricing_multiplier, payment_status, payment_method) "
                    + "VALUES ('00000000-0000-0000-0000-000000000020', 'VEH_001', '00000000-0000-0000-0000-000000000010', 100.00, 150.00, 1.50, 'COMPLETED', 'UPI')");
        }

        Path bundle = prepareBundle(false);
        var singleHistory = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("filesystem:" + bundle.toAbsolutePath()).load();
        // migrate() validates the already-applied V1/V2 checksums before running anything.
        assertEquals(17, singleHistory.migrate().migrationsExecuted);
        assertEquals(0, singleHistory.migrate().migrationsExecuted);
        singleHistory.validate();

        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL")) {
                rows.next();
                assertEquals(19, rows.getInt(1));
            }
            statement.execute("INSERT INTO geofence_violations (violation_id, vehicle_id, violation_type, detected_at) VALUES "
                    + "('00000000-0000-0000-0000-000000000030', 'VEH_001', 'INVALID_COORDINATES', CURRENT_TIMESTAMP)");
        }
        LegacyZoneConversionIntegrationTest.verifyApplicationStartsAndReadsLegacyData(postgres, replacementHash, bundle);
    }

    @Test
    void restoresV2BackupAndMigratesCopyWithoutChangingSource() throws Exception {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target("2").load().migrate();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var update = connection.prepareStatement("UPDATE user_accounts SET password_hash=?")) {
            update.setString(1, new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("LocalTest3!"));
            update.executeUpdate();
            statement.execute("CREATE DATABASE recovery_copy");
        }
        var dump = postgres.execInContainer("pg_dump", "-U", postgres.getUsername(), "-d", postgres.getDatabaseName(),
                "-Fc", "-f", "/tmp/v2-recovery.dump");
        assertEquals(0, dump.getExitCode(), dump.getStderr());
        var restore = postgres.execInContainer("pg_restore", "-U", postgres.getUsername(), "-d", "recovery_copy",
                "--exit-on-error", "/tmp/v2-recovery.dump");
        assertEquals(0, restore.getExitCode(), restore.getStderr());

        String copyUrl = "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432) + "/recovery_copy";
        Path bundle = prepareBundle(false);
        var recovery = Flyway.configure().dataSource(copyUrl, postgres.getUsername(), postgres.getPassword())
                .locations("filesystem:" + bundle.toAbsolutePath()).load();
        assertEquals(17, recovery.migrate().migrationsExecuted);
        recovery.validate();
        try (var source = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var copy = DriverManager.getConnection(copyUrl, postgres.getUsername(), postgres.getPassword());
             var sourceStatement = source.createStatement(); var copyStatement = copy.createStatement();
             var sourceRows = sourceStatement.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL");
             var copyRows = copyStatement.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL")) {
            sourceRows.next();
            copyRows.next();
            assertEquals(2, sourceRows.getInt(1));
            assertEquals(19, copyRows.getInt(1));
        }
        try (var copy = DriverManager.getConnection(copyUrl, postgres.getUsername(), postgres.getPassword());
             var statement = copy.createStatement();
             var rows = statement.executeQuery("SELECT (SELECT count(*) FROM users), (SELECT count(*) FROM legacy_user_account_id_map), "
                     + "(SELECT count(*) FROM legacy_toll_zone_id_map)")) {
            rows.next();
            org.junit.jupiter.api.Assertions.assertTrue(rows.getInt(1) > 0);
            assertEquals(rows.getInt(1), rows.getInt(2));
            org.junit.jupiter.api.Assertions.assertTrue(rows.getInt(3) > 0);
        }
    }

    @Test
    void rejectsAChangedAppliedV3BeforeTouchingData() throws Exception {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target("2").load().migrate();
        Path freshBundle = prepareBundle(true);
        var fresh = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("filesystem:" + freshBundle.toAbsolutePath()).load();
        org.junit.jupiter.api.Assertions.assertThrows(org.flywaydb.core.api.FlywayException.class, fresh::migrate);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO flyway_schema_history "
                    + "(installed_rank, version, description, type, script, checksum, installed_by, execution_time, success) "
                    + "VALUES (3, '3', 'different legacy migration', 'SQL', 'V3__different.sql', 0, 'test', 0, true)");
        }
        Path bundle = prepareBundle(false);
        var singleHistory = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("filesystem:" + bundle.toAbsolutePath()).load();
        org.junit.jupiter.api.Assertions.assertThrows(org.flywaydb.core.api.FlywayException.class, singleHistory::migrate);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT to_regclass('public.legacy_toll_zone_id_map') IS NULL, "
                     + "(SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL)")) {
            rows.next();
            org.junit.jupiter.api.Assertions.assertTrue(rows.getBoolean(1));
            assertEquals(3, rows.getInt(2));
        }
    }

    @Test
    void freshBundleStartsWithoutSampleUsersOrTolls() throws Exception {
        var flyway = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/fresh-migration").load();
        try (var rabbit = new org.testcontainers.containers.RabbitMQContainer("rabbitmq:3.12-management-alpine");
             var redis = new org.testcontainers.containers.GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379)) {
            rabbit.start();
            redis.start();
            try (var application = new org.springframework.boot.builder.SpringApplicationBuilder(com.example.tollTool.TollToolApplication.class)
                    .run("--spring.profiles.active=docker", "--JWT_SECRET=local-test-secret-at-least-32-bytes-long",
                            "--spring.datasource.url=" + postgres.getJdbcUrl(),
                            "--spring.datasource.username=" + postgres.getUsername(),
                            "--spring.datasource.password=" + postgres.getPassword(),
                            "--spring.rabbitmq.host=" + rabbit.getHost(), "--spring.rabbitmq.port=" + rabbit.getAmqpPort(),
                            "--spring.rabbitmq.username=" + rabbit.getAdminUsername(), "--spring.rabbitmq.password=" + rabbit.getAdminPassword(),
                            "--spring.data.redis.host=" + redis.getHost(), "--spring.data.redis.port=" + redis.getMappedPort(6379),
                            "--server.port=0", "--management.server.port=0", "--spring.rabbitmq.listener.simple.auto-startup=false")) {
                org.junit.jupiter.api.Assertions.assertTrue(application.isRunning());
                assertEquals(18, flyway.info().applied().length);
                assertEquals(0, flyway.migrate().migrationsExecuted);
                flyway.validate();
                assertEquals(0, application.getBean(com.example.tollTool.repository.UserRepository.class).count());
                assertEquals(0, application.getBean(com.example.tollTool.repository.VehicleRepository.class).count());
                assertEquals(0, application.getBean(com.example.tollTool.repository.TollTransactionRepository.class).count());
                assertEquals(0, application.getBean(com.example.tollTool.repository.PricingRuleRepository.class).count());
            }
        }
    }

    @Test
    void freshClasspathChainRefusesExistingSchemaWithoutHistory() throws Exception {
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE legacy_audit (id integer PRIMARY KEY)");
            statement.execute("INSERT INTO legacy_audit VALUES (1)");
        }
        var fresh = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/fresh-migration").baselineOnMigrate(false).load();
        org.junit.jupiter.api.Assertions.assertThrows(org.flywaydb.core.api.FlywayException.class, fresh::migrate);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*), to_regclass('public.flyway_schema_history') FROM legacy_audit")) {
            rows.next();
            assertEquals(1, rows.getInt(1));
            org.junit.jupiter.api.Assertions.assertNull(rows.getString(2));
        }
    }

    private Path prepareBundle(boolean fresh) throws Exception {
        Path bundle = tempDirectory.resolve(fresh ? "fresh-chain" : "recovery-chain");
        var command = new java.util.ArrayList<String>(java.util.List.of("sh", "scripts/prepare-recovery-chain.sh"));
        if (fresh) command.add("--fresh");
        command.add(bundle.toString());
        Process prepare = new ProcessBuilder(command)
                .redirectErrorStream(true).start();
        String output = new String(prepare.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(0, prepare.waitFor(), output);
        try (var files = Files.list(bundle)) {
            assertEquals(fresh ? 18 : 19, files.count());
        }
        return bundle;
    }

}
