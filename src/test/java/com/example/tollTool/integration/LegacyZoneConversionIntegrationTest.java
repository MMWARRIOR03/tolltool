package com.example.tollTool.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers
class LegacyZoneConversionIntegrationTest {
    @Container
    PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgis/postgis:15-3.3").asCompatibleSubstituteFor("postgres"))
            .withInitScript("postgis-init.sql");

    @Test
    void preservesLegacyMappingsAndReferencesOnV1V2Schema() throws Exception {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target("2").load().migrate();
        java.util.List<java.time.Instant> originalTimestamps;
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO route_segments (vehicle_id, toll_zone_id, entry_point, entry_time) "
                    + "VALUES ('VEH_001', 'ZONE_001', ST_SetSRID(ST_MakePoint(73.05, 19.05), 4326), CURRENT_TIMESTAMP)");
            try (var rows = statement.executeQuery("SELECT (SELECT updated_at FROM toll_zones WHERE zone_id='ZONE_001'), "
                    + "(SELECT updated_at FROM route_segments WHERE vehicle_id='VEH_001'), "
                    + "(SELECT updated_at FROM pricing_rules WHERE rule_name='Morning Peak Hours')")) {
                rows.next();
                originalTimestamps = java.util.List.of(rows.getTimestamp(1).toInstant(), rows.getTimestamp(2).toInstant(), rows.getTimestamp(3).toInstant());
            }
        }

        var recovery = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/recovery").table("flyway_recovery_history")
                .baselineOnMigrate(true).baselineVersion("2").target("3").load();
        assertEquals(1, recovery.migrate().migrationsExecuted);
        assertEquals(0, recovery.migrate().migrationsExecuted);

        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT (SELECT z.updated_at FROM toll_zones z JOIN legacy_toll_zone_id_map m ON m.zone_id=z.zone_id WHERE m.legacy_zone_id='ZONE_001'), "
                    + "(SELECT updated_at FROM route_segments WHERE vehicle_id='VEH_001'), "
                    + "(SELECT updated_at FROM pricing_rules WHERE rule_name='Morning Peak Hours')")) {
                rows.next();
                assertEquals(originalTimestamps, java.util.List.of(rows.getTimestamp(1).toInstant(), rows.getTimestamp(2).toInstant(), rows.getTimestamp(3).toInstant()));
            }
            try (var result = statement.executeQuery("SELECT count(*) FROM legacy_toll_zone_id_map")) {
                result.next();
                assertEquals(5, result.getInt(1));
            }
            try (var result = statement.executeQuery("SELECT count(*) FROM route_segments r "
                    + "JOIN legacy_toll_zone_id_map m ON m.zone_id = r.toll_zone_id WHERE m.legacy_zone_id = 'ZONE_001'")) {
                result.next();
                assertEquals(1, result.getInt(1));
            }
            try (var result = statement.executeQuery("SELECT count(*) FROM pricing_rules p "
                    + "JOIN legacy_toll_zone_id_map m ON m.zone_id = p.toll_zone_id")) {
                result.next();
                assertEquals(5, result.getInt(1));
            }
            assertThrows(java.sql.SQLException.class, () -> statement.execute(
                    "UPDATE route_segments SET toll_zone_id = '00000000-0000-0000-0000-000000000000'"));
        }
    }

    @Test
    void reconcilesLegacyTollsAndPricingWithoutLosingFinancialData() throws Exception {
        migrateThroughZoneConversion();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO route_segments (segment_id, vehicle_id, toll_zone_id, entry_point, entry_time, distance_km, status) "
                    + "SELECT '00000000-0000-0000-0000-000000000010', 'VEH_001', zone_id, "
                    + "ST_SetSRID(ST_MakePoint(73.05, 19.05), 4326), CURRENT_TIMESTAMP, 10.500, 'COMPLETED' "
                    + "FROM legacy_toll_zone_id_map WHERE legacy_zone_id = 'ZONE_001'");
            statement.execute("INSERT INTO toll_transactions (transaction_id, vehicle_id, segment_id, base_amount, final_amount, pricing_multiplier, payment_status, payment_method, payment_reference, updated_at) "
                    + "VALUES ('00000000-0000-0000-0000-000000000020', 'VEH_001', '00000000-0000-0000-0000-000000000010', 100.00, 150.00, 1.50, 'COMPLETED', 'UPI', 'legacy-payment', '2020-01-02 03:04:05+00')");
        }
        var recovery = recovery("4");
        assertEquals(1, recovery.migrate().migrationsExecuted);
        assertEquals(0, recovery.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT t.base_amount, t.total_amount, t.dynamic_multiplier, t.distance_km, t.payment_status, t.payment_method, t.payment_reference, m.legacy_zone_id, t.updated_at "
                    + "FROM toll_transactions t JOIN legacy_toll_zone_id_map m ON m.zone_id=t.toll_zone_id "
                    + "WHERE t.transaction_id='00000000-0000-0000-0000-000000000020'")) {
                rows.next();
                assertEquals(0, rows.getBigDecimal(1).compareTo(new java.math.BigDecimal("100.00")));
                assertEquals(0, rows.getBigDecimal(2).compareTo(new java.math.BigDecimal("150.00")));
                assertEquals(0, rows.getBigDecimal(3).compareTo(new java.math.BigDecimal("1.50")));
                assertEquals(0, rows.getBigDecimal(4).compareTo(new java.math.BigDecimal("10.500")));
                assertEquals("COMPLETED", rows.getString(5));
                assertEquals("UPI", rows.getString(6));
                assertEquals("legacy-payment", rows.getString(7));
                assertEquals("ZONE_001", rows.getString(8));
                assertEquals(java.time.Instant.parse("2020-01-02T03:04:05Z"), rows.getTimestamp(9).toInstant());
            }
            try (var rows = statement.executeQuery("SELECT count(*), count(*) FILTER (WHERE is_active), "
                    + "count(*) FILTER (WHERE legacy_is_active), count(*) FILTER (WHERE condition_expression::jsonb = condition_json) FROM pricing_rules")) {
                rows.next();
                assertEquals(5, rows.getInt(1));
                assertEquals(0, rows.getInt(2));
                assertEquals(5, rows.getInt(3));
                assertEquals(5, rows.getInt(4));
            }
            try (var rows = statement.executeQuery("SELECT count(*) FROM pricing_rule_days")) {
                rows.next();
                assertEquals(10, rows.getInt(1));
            }
            assertThrows(java.sql.SQLException.class, () -> statement.execute(
                    "UPDATE toll_transactions SET toll_zone_id = '00000000-0000-0000-0000-000000000000'"));
        }
        var later = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").table("flyway_followon_history")
                .baselineOnMigrate(true).baselineVersion("4").target("6").load();
        assertEquals(2, later.migrate().migrationsExecuted);
        assertEquals(0, later.migrate().migrationsExecuted);
    }

    @Test
    void refusesMissingDistanceAndRollsBackWithoutChangingTheTransaction() throws Exception {
        migrateThroughZoneConversion();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO route_segments (segment_id, vehicle_id, toll_zone_id, entry_point, entry_time) "
                    + "SELECT '00000000-0000-0000-0000-000000000010', 'VEH_001', zone_id, "
                    + "ST_SetSRID(ST_MakePoint(73.05, 19.05), 4326), CURRENT_TIMESTAMP "
                    + "FROM legacy_toll_zone_id_map WHERE legacy_zone_id = 'ZONE_001'");
            statement.execute("INSERT INTO toll_transactions (transaction_id, vehicle_id, segment_id, base_amount, final_amount, pricing_multiplier) "
                    + "VALUES ('00000000-0000-0000-0000-000000000020', 'VEH_001', '00000000-0000-0000-0000-000000000010', 100.00, 150.00, 1.50)");
        }
        assertThrows(org.flywaydb.core.api.FlywayException.class, () -> recovery("4").migrate());
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT final_amount, segment_id FROM toll_transactions WHERE transaction_id='00000000-0000-0000-0000-000000000020'")) {
            rows.next();
            assertEquals(0, rows.getBigDecimal(1).compareTo(new java.math.BigDecimal("150.00")));
            assertEquals("00000000-0000-0000-0000-000000000010", rows.getObject(2).toString());
        }
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("UPDATE route_segments SET distance_km=10 WHERE segment_id='00000000-0000-0000-0000-000000000010'");
            statement.execute("UPDATE toll_transactions SET vehicle_id='VEH_002' WHERE transaction_id='00000000-0000-0000-0000-000000000020'");
        }
        assertThrows(org.flywaydb.core.api.FlywayException.class, () -> recovery("4").migrate());
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT vehicle_id, final_amount FROM toll_transactions WHERE transaction_id='00000000-0000-0000-0000-000000000020'")) {
            rows.next();
            assertEquals("VEH_002", rows.getString(1));
            assertEquals(0, rows.getBigDecimal(2).compareTo(new java.math.BigDecimal("150.00")));
        }
    }

    @Test
    void convertsUnambiguousUsersAfterKnownSamplePasswordsAreReplaced() throws Exception {
        migrateThroughZoneConversion();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO route_segments (segment_id, vehicle_id, toll_zone_id, entry_point, entry_time, distance_km, status) "
                    + "SELECT '00000000-0000-0000-0000-000000000010', 'VEH_001', zone_id, "
                    + "ST_SetSRID(ST_MakePoint(73.05, 19.05), 4326), CURRENT_TIMESTAMP, 10.500, 'COMPLETED' "
                    + "FROM legacy_toll_zone_id_map WHERE legacy_zone_id = 'ZONE_001'");
            statement.execute("INSERT INTO toll_transactions (transaction_id, vehicle_id, segment_id, base_amount, final_amount, pricing_multiplier, payment_status, payment_method) "
                    + "VALUES ('00000000-0000-0000-0000-000000000020', 'VEH_001', '00000000-0000-0000-0000-000000000010', 100.00, 150.00, 1.50, 'COMPLETED', 'UPI')");
        }
        recovery("4").migrate();
        var later = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").table("flyway_followon_history")
                .baselineOnMigrate(true).baselineVersion("4").target("6").load();
        later.migrate();
        // The published V2 sample hash must not silently become a usable account.
        var blocked = assertThrows(org.flywaydb.core.api.FlywayException.class, () -> recovery("7").migrate());
        org.junit.jupiter.api.Assertions.assertTrue(blocked.getMessage().contains("sample password hashes"));

        String replacementHash = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("LocalTest3!");
        java.time.Instant originalVehicleUpdatedAt;
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var update = connection.prepareStatement("UPDATE user_accounts SET password_hash=?")) {
                update.setString(1, replacementHash);
                update.executeUpdate();
            }
            try (var rows = statement.executeQuery("SELECT updated_at FROM vehicles WHERE vehicle_id='VEH_001'")) {
                rows.next();
                originalVehicleUpdatedAt = rows.getTimestamp(1).toInstant();
            }
        }
        assertEquals(1, recovery("7").migrate().migrationsExecuted);
        assertEquals(0, recovery("7").migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT count(*), sum(account_balance), count(*) FILTER (WHERE email_verified OR phone_verified) FROM users")) {
                rows.next();
                assertEquals(3, rows.getInt(1));
                assertEquals(0, rows.getBigDecimal(2).compareTo(new java.math.BigDecimal("3300.00")));
                assertEquals(0, rows.getInt(3));
            }
            try (var rows = statement.executeQuery("SELECT m.legacy_owner_id, u.email, u.password_hash, v.updated_at "
                    + "FROM vehicles v JOIN legacy_vehicle_owner_map m ON m.vehicle_id=v.vehicle_id "
                    + "JOIN users u ON u.user_id=v.owner_id WHERE v.vehicle_id='VEH_001'")) {
                rows.next();
                assertEquals("USER_001", rows.getString(1));
                assertEquals("user1@example.com", rows.getString(2));
                assertEquals(replacementHash, rows.getString(3));
                assertEquals(originalVehicleUpdatedAt, rows.getTimestamp(4).toInstant());
            }
            assertThrows(java.sql.SQLException.class, () -> statement.execute(
                    "UPDATE vehicles SET owner_id='UNKNOWN_OWNER' WHERE vehicle_id='VEH_001'"));
        }
        var afterSeven = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").table("flyway_post7_history")
                .baselineOnMigrate(true).baselineVersion("7").target("10").load();
        assertEquals(3, afterSeven.migrate().migrationsExecuted);
        assertEquals(0, afterSeven.migrate().migrationsExecuted);
        // V11–V13 contain development seed data and are intentionally not run
        // in this recovery experiment. Separate histories do not form a deployable chain.
        var securityMigrations = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").table("flyway_post13_history")
                .baselineOnMigrate(true).baselineVersion("13").target("19").load();
        assertEquals(6, securityMigrations.migrate().migrationsExecuted);
        assertEquals(0, securityMigrations.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO geofence_violations (violation_id, vehicle_id, violation_type, detected_at) VALUES "
                    + "('00000000-0000-0000-0000-000000000030', 'VEH_001', 'INVALID_COORDINATES', '2020-01-02 12:00:00+05:30')");
            statement.execute("INSERT INTO vehicle_blacklist (blacklist_id, vehicle_id, blacklist_reason, blacklisted_by, blacklisted_at) VALUES "
                    + "('00000000-0000-0000-0000-000000000040', 'VEH_001', 'LEGAL_ORDER', 'operator', CURRENT_TIMESTAMP)");
        }
        var unsupportedReason = assertThrows(org.flywaydb.core.api.FlywayException.class, () -> recovery("21").migrate());
        org.junit.jupiter.api.Assertions.assertTrue(unsupportedReason.getMessage().contains("blacklist reasons"));
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT blacklist_reason FROM vehicle_blacklist WHERE blacklist_id='00000000-0000-0000-0000-000000000040'")) {
                rows.next();
                assertEquals("LEGAL_ORDER", rows.getString(1));
            }
            // A real operator must decide the appropriate mapping for each record.
            statement.execute("UPDATE vehicle_blacklist SET blacklist_reason='ADMINISTRATIVE' WHERE blacklist_id='00000000-0000-0000-0000-000000000040'");
        }
        assertEquals(1, recovery("21").migrate().migrationsExecuted);
        assertEquals(0, recovery("21").migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO system_event_logs (event_type, component, severity, cpu_usage_percent, updated_at) "
                    + "VALUES ('TEST', 'TEST', 'LOW', 23.45, '2020-01-02 03:04:05')");
            statement.execute("INSERT INTO toll_transaction_audit_logs (transaction_id, vehicle_id, event_type, transaction_status, amount, distance_km, entry_latitude, updated_at) "
                    + "VALUES ('audit-test', 'VEH_001', 'TEST', 'PENDING', 123.45, 12.345, 28.123456, '2020-01-02 03:04:05')");
        }
        assertEquals(1, recovery("22").migrate().migrationsExecuted);
        assertEquals(0, recovery("22").migrate().migrationsExecuted);
        var topUpMigration = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").table("flyway_post22_history")
                .baselineOnMigrate(true).baselineVersion("22").target("29").load();
        assertEquals(7, topUpMigration.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT amount, legacy_distance_km, legacy_entry_latitude, updated_at FROM toll_transaction_audit_logs WHERE transaction_id='audit-test'")) {
            rows.next();
            assertEquals(0, rows.getBigDecimal(1).compareTo(new java.math.BigDecimal("123.45")));
            assertEquals(0, rows.getBigDecimal(2).compareTo(new java.math.BigDecimal("12.345")));
            assertEquals(0, rows.getBigDecimal(3).compareTo(new java.math.BigDecimal("28.123456")));
            assertEquals(java.time.LocalDateTime.parse("2020-01-02T03:04:05"), rows.getObject(4, java.time.LocalDateTime.class));
        }
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT legacy_cpu_usage_percent, updated_at FROM system_event_logs WHERE event_type='TEST'")) {
            rows.next();
            assertEquals(0, rows.getBigDecimal(1).compareTo(new java.math.BigDecimal("23.45")));
            assertEquals(java.time.LocalDateTime.parse("2020-01-02T03:04:05"), rows.getObject(2, java.time.LocalDateTime.class));
        }
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT violation_id, violation_type, detected_at FROM geofence_violations")) {
            rows.next();
            assertEquals("00000000-0000-0000-0000-000000000030", rows.getString(1));
            assertEquals("INVALID_COORDINATES", rows.getString(2));
            assertEquals(java.time.LocalDateTime.parse("2020-01-02T06:30:00"), rows.getObject(3, java.time.LocalDateTime.class));
        }
        verifyApplicationStartsAndReadsLegacyData(postgres, replacementHash, null);
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT count(*) FROM users WHERE is_admin")) {
            rows.next();
            assertEquals(0, rows.getInt(1));
        }
    }

    @Test
    void refusesAmbiguousVehicleOwnershipWithoutChangingOwners() throws Exception {
        migrateThroughZoneConversion();
        recovery("4").migrate();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("INSERT INTO user_vehicles (user_id, vehicle_id) VALUES ('550e8400-e29b-41d4-a716-446655440002', 'VEH_001')");
        }
        var blocked = assertThrows(org.flywaydb.core.api.FlywayException.class, () -> recovery("7").migrate());
        org.junit.jupiter.api.Assertions.assertTrue(blocked.getMessage().contains("ambiguous owners"));
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT owner_id, (SELECT count(*) FROM user_vehicles WHERE vehicle_id='VEH_001') FROM vehicles WHERE vehicle_id='VEH_001'")) {
            rows.next();
            assertEquals("USER_001", rows.getString(1));
            assertEquals(2, rows.getInt(2));
        }
    }

    private void migrateThroughZoneConversion() {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration").target("2").load().migrate();
        recovery("3").migrate();
    }

    private Flyway recovery(String target) {
        return Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/recovery").table("flyway_recovery_history")
                .baselineOnMigrate(true).baselineVersion("2").target(target).load();
    }

    static void verifyApplicationStartsAndReadsLegacyData(PostgreSQLContainer<?> postgres, String replacementHash, java.nio.file.Path bundle) {
        try (var rabbit = new org.testcontainers.containers.RabbitMQContainer("rabbitmq:3.12-management-alpine");
             var redis = new org.testcontainers.containers.GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379)) {
            rabbit.start();
            redis.start();
            var args = new java.util.ArrayList<>(java.util.List.of(
                    "--spring.datasource.url=" + postgres.getJdbcUrl(),
                    "--spring.datasource.username=" + postgres.getUsername(),
                    "--spring.datasource.password=" + postgres.getPassword(),
                    "--spring.flyway.enabled=" + (bundle != null), "--spring.jpa.hibernate.ddl-auto=validate",
                    "--spring.rabbitmq.host=" + rabbit.getHost(), "--spring.rabbitmq.port=" + rabbit.getAmqpPort(),
                    "--spring.rabbitmq.username=" + rabbit.getAdminUsername(), "--spring.rabbitmq.password=" + rabbit.getAdminPassword(),
                    "--spring.data.redis.host=" + redis.getHost(), "--spring.data.redis.port=" + redis.getMappedPort(6379),
                    "--server.port=0", "--spring.rabbitmq.listener.simple.auto-startup=false"));
            if (bundle != null) {
                args.add("--spring.flyway.locations=filesystem:" + bundle.toAbsolutePath());
                args.add("--spring.flyway.baseline-on-migrate=false");
                args.add("--spring.flyway.out-of-order=false");
            }
            try (var application = new org.springframework.boot.builder.SpringApplicationBuilder(com.example.tollTool.TollToolApplication.class)
                    .run(args.toArray(String[]::new))) {
                org.junit.jupiter.api.Assertions.assertTrue(application.isRunning());
                var user = application.getBean(com.example.tollTool.repository.UserRepository.class)
                        .findById("LEGACY_550e8400e29b41d4a716446655440001").orElseThrow();
                assertEquals("user1@example.com", user.getEmail());
                assertEquals(replacementHash, user.getPasswordHash());
                var authentication = application.getBean(com.example.tollTool.service.AuthenticationService.class)
                        .authenticate(com.example.tollTool.dto.AuthenticationRequest.builder()
                                .emailOrUsername("user1@example.com").password("LocalTest3!").build());
                assertEquals(user.getUserId(), authentication.getUserId());
                org.junit.jupiter.api.Assertions.assertNotNull(authentication.getAccessToken());
                var vehicle = application.getBean(com.example.tollTool.repository.VehicleRepository.class).findById("VEH_001").orElseThrow();
                assertEquals(user.getUserId(), vehicle.getOwnerId());
                var transaction = application.getBean(com.example.tollTool.repository.TollTransactionRepository.class)
                        .findById(java.util.UUID.fromString("00000000-0000-0000-0000-000000000020")).orElseThrow();
                assertEquals(0, transaction.getTotalAmount().compareTo(new java.math.BigDecimal("150.00")));
                assertEquals(com.example.tollTool.entity.PaymentStatus.COMPLETED, transaction.getPaymentStatus());
                var rules = application.getBean(com.example.tollTool.repository.PricingRuleRepository.class).findAll();
                assertEquals(5, rules.size());
                org.junit.jupiter.api.Assertions.assertTrue(rules.stream().noneMatch(com.example.tollTool.entity.PricingRule::getIsActive));
                assertEquals(com.example.tollTool.entity.GeofenceViolationType.INVALID_COORDINATES,
                        application.getBean(com.example.tollTool.repository.GeofenceViolationRepository.class)
                                .findById("00000000-0000-0000-0000-000000000030").orElseThrow().getViolationType());
            }
        }
    }
}
