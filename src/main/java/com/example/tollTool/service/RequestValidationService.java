package com.example.tollTool.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

/**
 * Service for validating incoming requests and detecting malicious patterns.
 * Provides input validation and security checks for API requests.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RequestValidationService {

    private final SecurityAuditService securityAuditService;

    // Regex patterns for validation
    private static final Pattern VEHICLE_ID_PATTERN = Pattern.compile("^[A-Z0-9]{10,20}$");
    private static final Pattern USER_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{3,50}$");
    private static final Pattern COORDINATE_PATTERN = Pattern.compile("^-?\\d{1,3}\\.\\d{1,10}$");
    private static final Pattern SQL_INJECTION_PATTERN = Pattern.compile(
            "(?i).*(union|select|insert|update|delete|drop|create|alter|exec|script|javascript|vbscript).*");
    private static final Pattern XSS_PATTERN = Pattern.compile(
            "(?i).*(<script|javascript:|vbscript:|onload=|onerror=|onclick=).*");

    /**
     * Validates a vehicle ID format.
     * 
     * @param vehicleId Vehicle ID to validate
     * @return true if valid, false otherwise
     */
    public boolean isValidVehicleId(String vehicleId) {
        if (vehicleId == null || vehicleId.trim().isEmpty()) {
            return false;
        }
        return VEHICLE_ID_PATTERN.matcher(vehicleId.trim()).matches();
    }

    /**
     * Validates a user ID format.
     * 
     * @param userId User ID to validate
     * @return true if valid, false otherwise
     */
    public boolean isValidUserId(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            return false;
        }
        return USER_ID_PATTERN.matcher(userId.trim()).matches();
    }

    /**
     * Validates GPS coordinates.
     * 
     * @param latitude Latitude value
     * @param longitude Longitude value
     * @return true if valid coordinates, false otherwise
     */
    public boolean isValidCoordinates(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return false;
        }

        // Check coordinate ranges
        if (latitude < -90.0 || latitude > 90.0) {
            return false;
        }
        if (longitude < -180.0 || longitude > 180.0) {
            return false;
        }

        // Check if coordinates are within India's approximate bounds
        // India bounds: Latitude 8.4°N to 37.6°N, Longitude 68.7°E to 97.25°E
        if (latitude < 8.0 || latitude > 38.0) {
            log.warn("GPS coordinates outside India bounds: lat={}", latitude);
            return false;
        }
        if (longitude < 68.0 || longitude > 98.0) {
            log.warn("GPS coordinates outside India bounds: lon={}", longitude);
            return false;
        }

        return true;
    }

    /**
     * Validates GPS accuracy value.
     * 
     * @param accuracy GPS accuracy in meters
     * @return true if valid accuracy, false otherwise
     */
    public boolean isValidGpsAccuracy(Double accuracy) {
        if (accuracy == null) {
            return false;
        }
        // Accuracy should be positive and reasonable (less than 1000 meters)
        return accuracy > 0 && accuracy <= 1000.0;
    }

    /**
     * Validates speed value.
     * 
     * @param speed Speed in km/h
     * @return true if valid speed, false otherwise
     */
    public boolean isValidSpeed(Double speed) {
        if (speed == null) {
            return true; // Speed can be null
        }
        // Speed should be non-negative and reasonable (less than 300 km/h)
        return speed >= 0 && speed <= 300.0;
    }

    /**
     * Checks for SQL injection patterns in input.
     * 
     * @param input Input string to check
     * @param sourceIp Source IP for logging
     * @return true if input is safe, false if suspicious
     */
    public boolean checkForSqlInjection(String input, String sourceIp) {
        if (input == null) {
            return true;
        }

        if (SQL_INJECTION_PATTERN.matcher(input).matches()) {
            log.warn("Potential SQL injection attempt from {}: {}", sourceIp, input);
            securityAuditService.logSecurityEvent(
                    "SQL_INJECTION_ATTEMPT",
                    sourceIp,
                    "/*",
                    "Potential SQL injection in input: " + input.substring(0, Math.min(input.length(), 100)),
                    null
            );
            return false;
        }
        return true;
    }

    /**
     * Checks for XSS patterns in input.
     * 
     * @param input Input string to check
     * @param sourceIp Source IP for logging
     * @return true if input is safe, false if suspicious
     */
    public boolean checkForXss(String input, String sourceIp) {
        if (input == null) {
            return true;
        }

        if (XSS_PATTERN.matcher(input).matches()) {
            log.warn("Potential XSS attempt from {}: {}", sourceIp, input);
            securityAuditService.logSecurityEvent(
                    "XSS_ATTEMPT",
                    sourceIp,
                    "/*",
                    "Potential XSS in input: " + input.substring(0, Math.min(input.length(), 100)),
                    null
            );
            return false;
        }
        return true;
    }

    /**
     * Validates request headers for suspicious patterns.
     * 
     * @param userAgent User agent string
     * @param sourceIp Source IP for logging
     * @return true if headers are safe, false if suspicious
     */
    public boolean validateRequestHeaders(String userAgent, String sourceIp) {
        if (userAgent == null || userAgent.trim().isEmpty()) {
            log.warn("Empty user agent from {}", sourceIp);
            securityAuditService.logSecurityEvent(
                    "SUSPICIOUS_REQUEST",
                    sourceIp,
                    "/*",
                    "Empty or missing user agent",
                    userAgent
            );
            return false;
        }

        // Check for suspicious user agents
        String lowerUserAgent = userAgent.toLowerCase();
        if (lowerUserAgent.contains("sqlmap") || 
            lowerUserAgent.contains("nikto") || 
            lowerUserAgent.contains("nessus") ||
            lowerUserAgent.contains("burp") ||
            lowerUserAgent.contains("owasp")) {
            
            log.warn("Suspicious user agent from {}: {}", sourceIp, userAgent);
            securityAuditService.logSecurityEvent(
                    "SUSPICIOUS_USER_AGENT",
                    sourceIp,
                    "/*",
                    "Suspicious user agent detected",
                    userAgent
            );
            return false;
        }

        return true;
    }

    /**
     * Validates transaction amount.
     * 
     * @param amount Transaction amount
     * @return true if valid amount, false otherwise
     */
    public boolean isValidTransactionAmount(Double amount) {
        if (amount == null) {
            return false;
        }
        // Amount should be positive and reasonable (less than 10000 INR)
        return amount > 0 && amount <= 10000.0;
    }

    /**
     * Validates timestamp to prevent replay attacks.
     * 
     * @param timestamp Timestamp in milliseconds
     * @param maxAgeMinutes Maximum age in minutes
     * @return true if timestamp is recent enough, false otherwise
     */
    public boolean isValidTimestamp(Long timestamp, int maxAgeMinutes) {
        if (timestamp == null) {
            return false;
        }

        long currentTime = System.currentTimeMillis();
        long maxAge = maxAgeMinutes * 60 * 1000L; // Convert to milliseconds
        
        // Check if timestamp is too old
        if (currentTime - timestamp > maxAge) {
            return false;
        }
        
        // Check if timestamp is in the future (with 5 minute tolerance)
        if (timestamp > currentTime + (5 * 60 * 1000L)) {
            return false;
        }
        
        return true;
    }

    /**
     * Sanitizes input string by removing potentially dangerous characters.
     * 
     * @param input Input string to sanitize
     * @return Sanitized string
     */
    public String sanitizeInput(String input) {
        if (input == null) {
            return null;
        }

        // Remove HTML tags and script content
        String sanitized = input.replaceAll("<[^>]*>", "");
        
        // Remove SQL keywords (case insensitive)
        sanitized = sanitized.replaceAll("(?i)(union|select|insert|update|delete|drop|create|alter|exec)", "");
        
        // Remove JavaScript event handlers
        sanitized = sanitized.replaceAll("(?i)(javascript:|vbscript:|onload=|onerror=|onclick=)", "");
        
        // Trim whitespace
        return sanitized.trim();
    }

    /**
     * Comprehensive request validation.
     * 
     * @param input Input to validate
     * @param sourceIp Source IP address
     * @param userAgent User agent string
     * @return true if request is valid, false if suspicious
     */
    public boolean validateRequest(String input, String sourceIp, String userAgent) {
        // Validate headers
        if (!validateRequestHeaders(userAgent, sourceIp)) {
            return false;
        }

        // Check for malicious patterns
        if (!checkForSqlInjection(input, sourceIp)) {
            return false;
        }

        if (!checkForXss(input, sourceIp)) {
            return false;
        }

        return true;
    }
}