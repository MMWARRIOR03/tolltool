package com.example.tollTool.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
class SampleAccountMigrationIntegrationTest {
    private static final String SAMPLE_HASH = "$2b$12$QQhTv88o/YE8TX0JztVU0ucOpKZTDq/Zb/zVgeS6x.cf.SDAXRP2G";

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:15-3.3").asCompatibleSubstituteFor("postgres"));

    @Test
    void blocksOnlyActiveSampleAccountsWithTheOriginalPassword() throws Exception {
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE users (user_id varchar(50) PRIMARY KEY, status varchar(20) NOT NULL, password_hash varchar(255) NOT NULL)");
            statement.execute("CREATE TABLE vehicles (vehicle_id varchar(50) PRIMARY KEY)");
            statement.execute("CREATE TABLE toll_transactions (transaction_id uuid PRIMARY KEY, route_segment_id uuid NOT NULL)");
            statement.execute("INSERT INTO vehicles (vehicle_id) VALUES ('vehicle-1')");
            try (var insert = connection.prepareStatement("INSERT INTO users VALUES (?, ?, ?)")) {
                for (var row : new String[][] {
                        {"ADMIN_001", "ACTIVE", SAMPLE_HASH},
                        {"ADMIN_002", "ACTIVE", "changed-hash"},
                        {"OTHER_USER", "ACTIVE", SAMPLE_HASH},
                        {"ADMIN_003", "SUSPENDED", SAMPLE_HASH}}) {
                    insert.setString(1, row[0]);
                    insert.setString(2, row[1]);
                    insert.setString(3, row[2]);
                    insert.executeUpdate();
                }
            }
        }

        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("13")
                .load().migrate();

        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT user_id, status FROM users ORDER BY user_id")) {
            var actual = new java.util.HashMap<String, String>();
            while (rows.next()) actual.put(rows.getString(1), rows.getString(2));
            assertEquals(java.util.Map.of("ADMIN_001", "BLOCKED", "ADMIN_002", "ACTIVE",
                    "ADMIN_003", "SUSPENDED", "OTHER_USER", "ACTIVE"), actual);
        }
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT count(*) FROM users WHERE is_admin")) {
                rows.next();
                assertEquals(0, rows.getInt(1));
            }
            try (var rows = statement.executeQuery("SELECT device_secret_hash, device_credential_version FROM vehicles WHERE vehicle_id = 'vehicle-1'")) {
                rows.next();
                org.junit.jupiter.api.Assertions.assertNull(rows.getString(1));
                org.junit.jupiter.api.Assertions.assertNull(rows.getString(2));
            }
            statement.execute("INSERT INTO toll_transactions VALUES ('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000010')");
            org.junit.jupiter.api.Assertions.assertThrows(java.sql.SQLException.class, () -> statement.execute(
                    "INSERT INTO toll_transactions VALUES ('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000010')"));
        }
    }

    @Test
    void duplicateTransactionsPreventMigrationWithoutRemovingRecords() throws Exception {
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA duplicate_test");
            statement.execute("CREATE TABLE duplicate_test.toll_transactions (transaction_id uuid PRIMARY KEY, route_segment_id uuid NOT NULL)");
            statement.execute("INSERT INTO duplicate_test.toll_transactions VALUES "
                    + "('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000010'), "
                    + "('00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000010')");
        }
        var flyway = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("duplicate_test").baselineOnMigrate(true).baselineVersion("16")
                .locations("classpath:db/migration").load();
        org.junit.jupiter.api.Assertions.assertThrows(org.flywaydb.core.api.FlywayException.class, flyway::migrate);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*) FROM duplicate_test.toll_transactions")) {
            rows.next();
            assertEquals(2, rows.getInt(1));
        }
    }
}
