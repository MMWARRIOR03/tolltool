package com.example.tollTool.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@ConfigurationProperties(prefix = "app.external")
public class ExternalSystemProperties {

    private Rto rto = new Rto();
    private Government government = new Government();
    private ApiSecurity apiSecurity = new ApiSecurity();

    public static class Rto {
        private String baseUrl = "https://api.rto.gov.in";
        private String apiKey;
        private String secretKey;
        private Duration timeout = Duration.ofSeconds(30);
        private boolean enabled = true;
        private String vehicleValidationEndpoint = "/api/v1/vehicle/validate";
        private String ownershipVerificationEndpoint = "/api/v1/vehicle/ownership";
        private int maxRetryAttempts = 3;
        private Duration retryDelay = Duration.ofSeconds(5);

        // Getters and setters
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }

        public String getSecretKey() { return secretKey; }
        public void setSecretKey(String secretKey) { this.secretKey = secretKey; }

        public Duration getTimeout() { return timeout; }
        public void setTimeout(Duration timeout) { this.timeout = timeout; }

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getVehicleValidationEndpoint() { return vehicleValidationEndpoint; }
        public void setVehicleValidationEndpoint(String vehicleValidationEndpoint) { 
            this.vehicleValidationEndpoint = vehicleValidationEndpoint; 
        }

        public String getOwnershipVerificationEndpoint() { return ownershipVerificationEndpoint; }
        public void setOwnershipVerificationEndpoint(String ownershipVerificationEndpoint) { 
            this.ownershipVerificationEndpoint = ownershipVerificationEndpoint; 
        }

        public int getMaxRetryAttempts() { return maxRetryAttempts; }
        public void setMaxRetryAttempts(int maxRetryAttempts) { this.maxRetryAttempts = maxRetryAttempts; }

        public Duration getRetryDelay() { return retryDelay; }
        public void setRetryDelay(Duration retryDelay) { this.retryDelay = retryDelay; }
    }

    public static class Government {
        private String baseUrl = "https://api.gov.in";
        private String apiKey;
        private String clientId;
        private String clientSecret;
        private Duration timeout = Duration.ofSeconds(45);
        private boolean enabled = true;
        private String complianceReportingEndpoint = "/api/v1/compliance/report";
        private String auditDataEndpoint = "/api/v1/audit/submit";
        private String vehicleRegistryEndpoint = "/api/v1/registry/vehicle";
        private int maxRetryAttempts = 3;
        private Duration retryDelay = Duration.ofSeconds(10);

        // Getters and setters
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }

        public String getClientId() { return clientId; }
        public void setClientId(String clientId) { this.clientId = clientId; }

        public String getClientSecret() { return clientSecret; }
        public void setClientSecret(String clientSecret) { this.clientSecret = clientSecret; }

        public Duration getTimeout() { return timeout; }
        public void setTimeout(Duration timeout) { this.timeout = timeout; }

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }

        public String getComplianceReportingEndpoint() { return complianceReportingEndpoint; }
        public void setComplianceReportingEndpoint(String complianceReportingEndpoint) { 
            this.complianceReportingEndpoint = complianceReportingEndpoint; 
        }

        public String getAuditDataEndpoint() { return auditDataEndpoint; }
        public void setAuditDataEndpoint(String auditDataEndpoint) { this.auditDataEndpoint = auditDataEndpoint; }

        public String getVehicleRegistryEndpoint() { return vehicleRegistryEndpoint; }
        public void setVehicleRegistryEndpoint(String vehicleRegistryEndpoint) { 
            this.vehicleRegistryEndpoint = vehicleRegistryEndpoint; 
        }

        public int getMaxRetryAttempts() { return maxRetryAttempts; }
        public void setMaxRetryAttempts(int maxRetryAttempts) { this.maxRetryAttempts = maxRetryAttempts; }

        public Duration getRetryDelay() { return retryDelay; }
        public void setRetryDelay(Duration retryDelay) { this.retryDelay = retryDelay; }
    }

    public static class ApiSecurity {
        private boolean enableKeyRotation = true;
        private Duration keyRotationInterval = Duration.ofDays(30);
        private String keyEncryptionAlgorithm = "AES-256-GCM";
        private boolean enableRequestSigning = true;
        private String signingAlgorithm = "HMAC-SHA256";
        private Duration requestTimestampTolerance = Duration.ofMinutes(5);

        // Getters and setters
        public boolean isEnableKeyRotation() { return enableKeyRotation; }
        public void setEnableKeyRotation(boolean enableKeyRotation) { this.enableKeyRotation = enableKeyRotation; }

        public Duration getKeyRotationInterval() { return keyRotationInterval; }
        public void setKeyRotationInterval(Duration keyRotationInterval) { this.keyRotationInterval = keyRotationInterval; }

        public String getKeyEncryptionAlgorithm() { return keyEncryptionAlgorithm; }
        public void setKeyEncryptionAlgorithm(String keyEncryptionAlgorithm) { 
            this.keyEncryptionAlgorithm = keyEncryptionAlgorithm; 
        }

        public boolean isEnableRequestSigning() { return enableRequestSigning; }
        public void setEnableRequestSigning(boolean enableRequestSigning) { 
            this.enableRequestSigning = enableRequestSigning; 
        }

        public String getSigningAlgorithm() { return signingAlgorithm; }
        public void setSigningAlgorithm(String signingAlgorithm) { this.signingAlgorithm = signingAlgorithm; }

        public Duration getRequestTimestampTolerance() { return requestTimestampTolerance; }
        public void setRequestTimestampTolerance(Duration requestTimestampTolerance) { 
            this.requestTimestampTolerance = requestTimestampTolerance; 
        }
    }

    // Main class getters and setters
    public Rto getRto() { return rto; }
    public void setRto(Rto rto) { this.rto = rto; }

    public Government getGovernment() { return government; }
    public void setGovernment(Government government) { this.government = government; }

    public ApiSecurity getApiSecurity() { return apiSecurity; }
    public void setApiSecurity(ApiSecurity apiSecurity) { this.apiSecurity = apiSecurity; }
}