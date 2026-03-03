package com.example.tollTool.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for the GPS toll system.
 * Centralizes all application-specific configuration values.
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "app")
public class TollSystemProperties {

    private Jwt jwt = new Jwt();
    private Gps gps = new Gps();
    private Toll toll = new Toll();

    @Data
    public static class Jwt {
        private String secret;
        private long expiration;
        private long refreshExpiration;
    }

    @Data
    public static class Gps {
        private double accuracyThreshold;
        private double maxSpeedThreshold;
        private double teleportationThreshold;
        private int signalLossTimeout;
    }

    @Data
    public static class Toll {
        private int gracePeriodDays;
        private int maxRetryAttempts;
        private int retryDelaySeconds;
    }
}