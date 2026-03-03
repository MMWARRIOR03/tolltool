package com.example.tollTool.service;

import com.example.tollTool.config.ExternalSystemProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class ApiKeyManagementService {

    private static final Logger logger = LoggerFactory.getLogger(ApiKeyManagementService.class);
    
    private static final String API_KEY_PREFIX = "api_key:";
    private static final String KEY_ROTATION_PREFIX = "key_rotation:";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_LENGTH = 16;
    
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    
    @Autowired
    private ExternalSystemProperties externalSystemProperties;
    
    @Autowired
    private EncryptionService encryptionService;
    
    @Autowired
    private SecurityAuditService securityAuditService;

    /**
     * Retrieves and decrypts API key for the specified service
     */
    public String getApiKey(String serviceName) {
        try {
            String cacheKey = API_KEY_PREFIX + serviceName;
            String encryptedKey = (String) redisTemplate.opsForValue().get(cacheKey);
            
            if (encryptedKey != null) {
                return decryptApiKey(encryptedKey);
            }
            
            // Fallback to configuration if not in cache
            String configKey = getConfigurationApiKey(serviceName);
            if (configKey != null) {
                // Cache the encrypted version
                cacheEncryptedApiKey(serviceName, configKey);
                return configKey;
            }
            
            logger.warn("API key not found for service: {}", serviceName);
            return null;
            
        } catch (Exception e) {
            logger.error("Error retrieving API key for service: {}", serviceName, e);
            securityAuditService.logSecurityEvent("API_KEY_RETRIEVAL_ERROR", 
                Map.of("service", serviceName, "error", e.getMessage()));
            return null;
        }
    }

    /**
     * Securely stores encrypted API key in cache
     */
    public void storeApiKey(String serviceName, String apiKey) {
        try {
            String encryptedKey = encryptApiKey(apiKey);
            String cacheKey = API_KEY_PREFIX + serviceName;
            
            // Store with expiration based on rotation interval
            long expirationSeconds = externalSystemProperties.getApiSecurity()
                .getKeyRotationInterval().toSeconds();
            
            redisTemplate.opsForValue().set(cacheKey, encryptedKey, 
                expirationSeconds, TimeUnit.SECONDS);
            
            // Store rotation metadata
            storeKeyRotationMetadata(serviceName);
            
            securityAuditService.logSecurityEvent("API_KEY_STORED", 
                Map.of("service", serviceName, "timestamp", LocalDateTime.now().toString()));
            
            logger.info("API key stored securely for service: {}", serviceName);
            
        } catch (Exception e) {
            logger.error("Error storing API key for service: {}", serviceName, e);
            securityAuditService.logSecurityEvent("API_KEY_STORAGE_ERROR", 
                Map.of("service", serviceName, "error", e.getMessage()));
        }
    }

    /**
     * Rotates API keys for all configured services
     */
    @Scheduled(fixedRateString = "#{@externalSystemProperties.apiSecurity.keyRotationInterval.toMillis()}")
    public void rotateApiKeys() {
        if (!externalSystemProperties.getApiSecurity().isEnableKeyRotation()) {
            return;
        }
        
        logger.info("Starting API key rotation process");
        
        try {
            // Rotate RTO API key
            if (externalSystemProperties.getRto().isEnabled()) {
                rotateServiceApiKey("rto");
            }
            
            // Rotate Government API key
            if (externalSystemProperties.getGovernment().isEnabled()) {
                rotateServiceApiKey("government");
            }
            
            securityAuditService.logSecurityEvent("API_KEY_ROTATION_COMPLETED", 
                Map.of("timestamp", LocalDateTime.now().toString()));
            
        } catch (Exception e) {
            logger.error("Error during API key rotation", e);
            securityAuditService.logSecurityEvent("API_KEY_ROTATION_ERROR", 
                Map.of("error", e.getMessage()));
        }
    }

    /**
     * Validates API key signature and timestamp
     */
    public boolean validateApiKeyRequest(String serviceName, String signature, String timestamp) {
        try {
            if (!externalSystemProperties.getApiSecurity().isEnableRequestSigning()) {
                return true;
            }
            
            // Validate timestamp tolerance
            LocalDateTime requestTime = LocalDateTime.parse(timestamp, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            LocalDateTime now = LocalDateTime.now();
            long minutesDiff = java.time.Duration.between(requestTime, now).toMinutes();
            
            if (Math.abs(minutesDiff) > externalSystemProperties.getApiSecurity()
                .getRequestTimestampTolerance().toMinutes()) {
                logger.warn("Request timestamp outside tolerance for service: {}", serviceName);
                return false;
            }
            
            // Validate signature
            String apiKey = getApiKey(serviceName);
            if (apiKey == null) {
                return false;
            }
            
            String expectedSignature = generateRequestSignature(apiKey, timestamp);
            boolean isValid = signature.equals(expectedSignature);
            
            if (!isValid) {
                securityAuditService.logSecurityEvent("INVALID_API_KEY_SIGNATURE", 
                    Map.of("service", serviceName, "timestamp", timestamp));
            }
            
            return isValid;
            
        } catch (Exception e) {
            logger.error("Error validating API key request for service: {}", serviceName, e);
            return false;
        }
    }

    /**
     * Generates request signature for API authentication
     */
    public String generateRequestSignature(String apiKey, String timestamp) {
        try {
            String algorithm = externalSystemProperties.getApiSecurity().getSigningAlgorithm();
            String data = apiKey + ":" + timestamp;
            
            return encryptionService.generateHmacSignature(data, apiKey, algorithm);
            
        } catch (Exception e) {
            logger.error("Error generating request signature", e);
            return null;
        }
    }

    /**
     * Retrieves API key headers for external service calls
     */
    public Map<String, String> getApiKeyHeaders(String serviceName) {
        Map<String, String> headers = new HashMap<>();
        
        try {
            String apiKey = getApiKey(serviceName);
            if (apiKey == null) {
                return headers;
            }
            
            headers.put("X-API-Key", apiKey);
            
            if (externalSystemProperties.getApiSecurity().isEnableRequestSigning()) {
                String timestamp = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                String signature = generateRequestSignature(apiKey, timestamp);
                
                headers.put("X-Timestamp", timestamp);
                headers.put("X-Signature", signature);
            }
            
            // Add service-specific headers
            if ("rto".equals(serviceName)) {
                String secretKey = getSecretKey("rto");
                if (secretKey != null) {
                    headers.put("X-Secret-Key", secretKey);
                }
            } else if ("government".equals(serviceName)) {
                String clientId = externalSystemProperties.getGovernment().getClientId();
                if (clientId != null) {
                    headers.put("X-Client-ID", clientId);
                }
            }
            
        } catch (Exception e) {
            logger.error("Error generating API key headers for service: {}", serviceName, e);
        }
        
        return headers;
    }

    private String encryptApiKey(String apiKey) throws Exception {
        return encryptionService.encrypt(apiKey);
    }

    private String decryptApiKey(String encryptedKey) throws Exception {
        return encryptionService.decrypt(encryptedKey);
    }

    private String getConfigurationApiKey(String serviceName) {
        switch (serviceName.toLowerCase()) {
            case "rto":
                return externalSystemProperties.getRto().getApiKey();
            case "government":
                return externalSystemProperties.getGovernment().getApiKey();
            default:
                return null;
        }
    }

    private String getSecretKey(String serviceName) {
        switch (serviceName.toLowerCase()) {
            case "rto":
                return externalSystemProperties.getRto().getSecretKey();
            case "government":
                return externalSystemProperties.getGovernment().getClientSecret();
            default:
                return null;
        }
    }

    private void cacheEncryptedApiKey(String serviceName, String apiKey) {
        try {
            storeApiKey(serviceName, apiKey);
        } catch (Exception e) {
            logger.error("Error caching API key for service: {}", serviceName, e);
        }
    }

    private void rotateServiceApiKey(String serviceName) {
        try {
            // In a real implementation, this would call the external service
            // to generate a new API key. For now, we'll simulate key rotation
            String currentKey = getApiKey(serviceName);
            if (currentKey != null) {
                // Generate new key (simulated)
                String newKey = generateNewApiKey(serviceName);
                storeApiKey(serviceName, newKey);
                
                logger.info("API key rotated for service: {}", serviceName);
            }
        } catch (Exception e) {
            logger.error("Error rotating API key for service: {}", serviceName, e);
        }
    }

    private String generateNewApiKey(String serviceName) {
        // Simulate API key generation - in real implementation,
        // this would call the external service API
        SecureRandom random = new SecureRandom();
        byte[] keyBytes = new byte[32];
        random.nextBytes(keyBytes);
        return Base64.getEncoder().encodeToString(keyBytes);
    }

    private void storeKeyRotationMetadata(String serviceName) {
        try {
            String metadataKey = KEY_ROTATION_PREFIX + serviceName;
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("lastRotation", LocalDateTime.now().toString());
            metadata.put("nextRotation", LocalDateTime.now()
                .plus(externalSystemProperties.getApiSecurity().getKeyRotationInterval()).toString());
            
            redisTemplate.opsForHash().putAll(metadataKey, metadata);
            
        } catch (Exception e) {
            logger.error("Error storing key rotation metadata for service: {}", serviceName, e);
        }
    }
}