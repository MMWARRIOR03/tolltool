package com.example.tollTool.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for security settings.
 * Contains encryption keys, rate limits, and other security parameters.
 */
@Configuration
@ConfigurationProperties(prefix = "toll.security")
@Data
public class SecurityProperties {

    /**
     * Encryption configuration.
     */
    private Encryption encryption = new Encryption();

    /**
     * Rate limiting configuration.
     */
    private RateLimit rateLimit = new RateLimit();

    /**
     * Audit logging configuration.
     */
    private Audit audit = new Audit();

    @Data
    public static class Encryption {
        /**
         * AES-256 encryption key (base64 encoded).
         * Should be set via environment variable in production.
         */
        private String key;

        /**
         * Whether to encrypt GPS coordinates.
         */
        private boolean encryptGpsData = true;

        /**
         * Whether to encrypt payment data.
         */
        private boolean encryptPaymentData = true;
    }

    @Data
    public static class RateLimit {
        /**
         * GPS requests per minute per vehicle.
         */
        private int gpsRequestsPerMinute = 60;

        /**
         * API requests per minute per IP.
         */
        private int apiRequestsPerMinute = 100;

        /**
         * Authentication requests per minute per IP.
         */
        private int authRequestsPerMinute = 10;

        /**
         * Payment requests per minute per user.
         */
        private int paymentRequestsPerMinute = 20;

        /**
         * Whether rate limiting is enabled.
         */
        private boolean enabled = true;
    }

    @Data
    public static class Audit {
        /**
         * Whether security audit logging is enabled.
         */
        private boolean enabled = true;

        /**
         * Number of days to keep audit logs.
         */
        private int retentionDays = 90;

        /**
         * Whether to log GPS data access.
         */
        private boolean logGpsAccess = true;

        /**
         * Whether to log payment events.
         */
        private boolean logPaymentEvents = true;

        /**
         * Whether to log admin actions.
         */
        private boolean logAdminActions = true;
    }
}