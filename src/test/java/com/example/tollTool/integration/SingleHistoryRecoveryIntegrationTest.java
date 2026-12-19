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
        assertEquals(24, singleHistory.migrate().migrationsExecuted);
        assertEquals(0, singleHistory.migrate().migrationsExecuted);
        singleHistory.validate();

        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL")) {
                rows.next();
                assertEquals(26, rows.getInt(1));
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
        assertEquals(24, recovery.migrate().migrationsExecuted);
        recovery.validate();
        try (var source = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var copy = DriverManager.getConnection(copyUrl, postgres.getUsername(), postgres.getPassword());
             var sourceStatement = source.createStatement(); var copyStatement = copy.createStatement();
             var sourceRows = sourceStatement.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL");
             var copyRows = copyStatement.executeQuery("SELECT count(*) FROM flyway_schema_history WHERE success AND version IS NOT NULL")) {
            sourceRows.next();
            copyRows.next();
            assertEquals(2, sourceRows.getInt(1));
            assertEquals(26, copyRows.getInt(1));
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
                            "--app.payment.simulation-enabled=true",
                            "--spring.datasource.url=" + postgres.getJdbcUrl(),
                            "--spring.datasource.username=" + postgres.getUsername(),
                            "--spring.datasource.password=" + postgres.getPassword(),
                            "--spring.rabbitmq.host=" + rabbit.getHost(), "--spring.rabbitmq.port=" + rabbit.getAmqpPort(),
                            "--spring.rabbitmq.username=" + rabbit.getAdminUsername(), "--spring.rabbitmq.password=" + rabbit.getAdminPassword(),
                            "--spring.data.redis.host=" + redis.getHost(), "--spring.data.redis.port=" + redis.getMappedPort(6379),
                            "--server.port=0", "--management.server.port=0", "--spring.rabbitmq.listener.simple.auto-startup=false")) {
                org.junit.jupiter.api.Assertions.assertTrue(application.isRunning());
                assertEquals(25, flyway.info().applied().length);
                assertEquals(0, flyway.migrate().migrationsExecuted);
                flyway.validate();
                assertEquals(0, application.getBean(com.example.tollTool.repository.UserRepository.class).count());
                assertEquals(0, application.getBean(com.example.tollTool.repository.VehicleRepository.class).count());
                assertEquals(0, application.getBean(com.example.tollTool.repository.TollTransactionRepository.class).count());
                assertEquals(0, application.getBean(com.example.tollTool.repository.PricingRuleRepository.class).count());
                var rule = com.example.tollTool.entity.PricingRule.builder().ruleName("Fresh test")
                        .ruleCode("FRESH_TEST").pricingType(com.example.tollTool.entity.PricingType.TIME_BASED)
                        .multiplier(new java.math.BigDecimal("1.500"))
                        .effectiveFrom(java.time.LocalDateTime.now().minusDays(1)).build();
                application.getBean(com.example.tollTool.repository.PricingRuleRepository.class).saveAndFlush(rule);
                try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                     var statement = connection.createStatement();
                     var rows = statement.executeQuery("SELECT condition_json::text FROM pricing_rules WHERE rule_code='FRESH_TEST'")) {
                    rows.next();
                    assertEquals("{}", rows.getString(1));
                }
                var users = application.getBean(com.example.tollTool.repository.UserRepository.class);
                users.saveAndFlush(com.example.tollTool.entity.User.builder().userId("FRESH_OWNER")
                        .email("fresh@example.com").phoneNumber("+919876543211")
                        .firstName("Fresh").lastName("Test").build());
                application.getBean(com.example.tollTool.repository.VehicleRepository.class).saveAndFlush(
                        com.example.tollTool.entity.Vehicle.builder().vehicleId("FRESH_VEHICLE")
                                .registrationNumber("MH12AB4321").vehicleType(com.example.tollTool.entity.VehicleType.CAR)
                                .ownerId("FRESH_OWNER").deviceId("FRESH_DEVICE").build());
                var geometry = new org.locationtech.jts.geom.GeometryFactory(new org.locationtech.jts.geom.PrecisionModel(), 4326);
                var zone = com.example.tollTool.entity.TollZone.builder().zoneName("Fresh zone")
                        .roadType(com.example.tollTool.entity.RoadType.HIGHWAY).baseRate(new java.math.BigDecimal("2.50"))
                        .geofence(geometry.createPolygon(new org.locationtech.jts.geom.Coordinate[]{
                                new org.locationtech.jts.geom.Coordinate(77.0, 28.0), new org.locationtech.jts.geom.Coordinate(77.01, 28.0),
                                new org.locationtech.jts.geom.Coordinate(77.01, 28.01), new org.locationtech.jts.geom.Coordinate(77.0, 28.01),
                                new org.locationtech.jts.geom.Coordinate(77.0, 28.0)})).build();
                application.getBean(com.example.tollTool.repository.TollZoneRepository.class).saveAndFlush(zone);
                var gps = application.getBean(com.example.tollTool.service.GPSProcessingService.class);
                var now = java.time.LocalDateTime.now();
                for (int i = 0; i < 3; i++) {
                    String longitude = new String[]{"76.999", "77.001", "77.011"}[i];
                    var point = com.example.tollTool.dto.LocationUpdateRequest.builder().vehicleId("FRESH_VEHICLE")
                            .deviceId("FRESH_DEVICE").latitude(new java.math.BigDecimal("28.005"))
                            .longitude(new java.math.BigDecimal(longitude)).speed(new java.math.BigDecimal("45"))
                            .accuracy(new java.math.BigDecimal("2")).satellites(8).timestamp(now.minusMinutes(6 - i * 2)).build();
                    var response = gps.processLocationUpdate(point);
                    assertEquals("SUCCESS", response.getStatus());
                }
                var tolls = application.getBean(com.example.tollTool.repository.TollTransactionRepository.class);
                var transactions = tolls.findByVehicleIdOrderByTransactionTimeDesc("FRESH_VEHICLE");
                assertEquals(1, transactions.size());
                var transaction = transactions.get(0);
                var payments = application.getBean(com.example.tollTool.service.PaymentService.class);
                payments.selectPaymentMethod(transaction.getTransactionId(), com.example.tollTool.entity.PaymentMethod.UPI);
                var result = payments.processPaymentByTransactionId(transaction.getTransactionId()).get(15, java.util.concurrent.TimeUnit.SECONDS);
                org.junit.jupiter.api.Assertions.assertTrue(result.isSuccess());
                assertEquals(com.example.tollTool.entity.PaymentStatus.COMPLETED,
                        tolls.findById(transaction.getTransactionId()).orElseThrow().getPaymentStatus());
                var deviceVehicle = application.getBean(com.example.tollTool.repository.VehicleRepository.class).findById("FRESH_VEHICLE").orElseThrow();
                deviceVehicle.setDeviceSecretHash("test-only-hash");
                deviceVehicle.setDeviceCredentialVersion(java.util.UUID.randomUUID().toString());
                application.getBean(com.example.tollTool.repository.VehicleRepository.class).saveAndFlush(deviceVehicle);
                var latePoint = com.example.tollTool.dto.LocationUpdateRequest.builder().vehicleId("FRESH_VEHICLE").deviceId("FRESH_DEVICE")
                        .latitude(new java.math.BigDecimal("28.005")).longitude(new java.math.BigDecimal("77.002"))
                        .speed(new java.math.BigDecimal("45")).accuracy(new java.math.BigDecimal("2")).satellites(8)
                        .timestamp(now.minusMinutes(5)).sequenceEpoch(java.util.UUID.randomUUID()).sequenceNumber(1L).build();
                var lateReceipt = application.getBean(com.example.tollTool.service.OfflineGpsReplayService.class).submit(latePoint);
                assertEquals(com.example.tollTool.entity.OfflineGpsPoint.State.REVIEW_REQUIRED, lateReceipt.state());
                assertEquals(1, tolls.findByVehicleIdOrderByTransactionTimeDesc("FRESH_VEHICLE").size());
                var held = application.getBean(com.example.tollTool.repository.RouteSegmentRepository.class).saveAndFlush(
                        com.example.tollTool.entity.RouteSegment.builder().vehicleId("FRESH_VEHICLE").tollZoneId(zone.getZoneId())
                                .entryPoint(geometry.createPoint(new org.locationtech.jts.geom.Coordinate(77.001, 28.005)))
                                .entryTime(now).status(com.example.tollTool.entity.SegmentStatus.FRAUD_SUSPECTED)
                                .fraudFlags("UNTRUSTED_GPS_UPDATE").build());
                var reviewService = application.getBean(com.example.tollTool.service.RouteReviewService.class);
                org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                        () -> reviewService.evidence(held.getSegmentId(), 0, 20));
                var holdPoint = application.getBean(com.example.tollTool.repository.LocationDataRepository.class).saveAndFlush(
                        com.example.tollTool.entity.LocationData.builder().vehicleId("FRESH_VEHICLE")
                                .latitude(new java.math.BigDecimal("28.005")).longitude(new java.math.BigDecimal("77.001"))
                                .timestamp(now).isValid(false).build());
                held.setHoldLocationId(holdPoint.getLocationId());
                application.getBean(com.example.tollTool.repository.RouteSegmentRepository.class).saveAndFlush(held);
                var evidence = reviewService.evidence(held.getSegmentId(), 0, 20);
                assertEquals(holdPoint.getLocationId(), evidence.holdLocationId());
                assertEquals(1, evidence.points().getTotalElements());
                var review = reviewService.decide(held.getSegmentId(), "FRESH_ADMIN", com.example.tollTool.entity.RouteReview.Decision.CANCELLED,
                                "Insufficient trusted data");
                assertEquals(com.example.tollTool.entity.RouteReview.Decision.CANCELLED, review.decision());
                assertEquals(1, tolls.findByVehicleIdOrderByTransactionTimeDesc("FRESH_VEHICLE").size());
                application.getBean(com.example.tollTool.repository.VehicleRepository.class).saveAndFlush(
                        com.example.tollTool.entity.Vehicle.builder().vehicleId("FRESH_HOLD_VEHICLE")
                                .registrationNumber("MH12AB4322").vehicleType(com.example.tollTool.entity.VehicleType.CAR)
                                .ownerId("FRESH_OWNER").deviceId("FRESH_HOLD_DEVICE").build());
                com.example.tollTool.dto.LocationUpdateResponse heldResponse = null;
                for (int i = 0; i < 3; i++) {
                    String longitude = new String[]{"76.999", "77.001", "77.011"}[i];
                    var point = com.example.tollTool.dto.LocationUpdateRequest.builder().vehicleId("FRESH_HOLD_VEHICLE")
                            .deviceId("FRESH_HOLD_DEVICE").latitude(new java.math.BigDecimal("28.005"))
                            .longitude(new java.math.BigDecimal(longitude)).speed(new java.math.BigDecimal("45"))
                            .accuracy(new java.math.BigDecimal("2")).satellites(8).timestamp(now.minusMinutes(20 - i * 9)).build();
                    heldResponse = gps.processLocationUpdate(point);
                }
                org.junit.jupiter.api.Assertions.assertTrue(heldResponse.getMessage().contains("review"));
                var heldRoutes = application.getBean(com.example.tollTool.repository.RouteSegmentRepository.class)
                        .findByVehicleIdAndStatus("FRESH_HOLD_VEHICLE", com.example.tollTool.entity.SegmentStatus.FRAUD_SUSPECTED);
                assertEquals(1, heldRoutes.size());
                var heldEvidence = reviewService.evidence(heldRoutes.get(0).getSegmentId(), 0, 20);
                assertEquals(heldResponse.getLocationId(), heldEvidence.holdLocationId());
                assertEquals(2, heldEvidence.points().getTotalElements());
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
            assertEquals(fresh ? 25 : 26, files.count());
        }
        return bundle;
    }

}
