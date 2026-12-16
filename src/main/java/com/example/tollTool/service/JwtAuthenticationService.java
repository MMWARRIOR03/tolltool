package com.example.tollTool.service;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Service for JWT token generation, validation, and parsing.
 * Handles authentication tokens for the toll system with security metrics integration.
 */
@Service
@Slf4j
public class JwtAuthenticationService {

    private final SecretKey secretKey;
    private final long jwtExpirationMs;
    private final long refreshTokenExpirationMs;
    private final String jwtIssuer;
    private final SecurityMetricsService securityMetricsService;

    public JwtAuthenticationService(
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.jwt.expiration-ms:86400000}") long jwtExpirationMs, // 24 hours
            @Value("${app.jwt.refresh-expiration-ms:604800000}") long refreshTokenExpirationMs, // 7 days
            @Value("${app.jwt.issuer:toll-system}") String jwtIssuer,
            SecurityMetricsService securityMetricsService) {
        
        this.secretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes());
        this.jwtExpirationMs = jwtExpirationMs;
        this.refreshTokenExpirationMs = refreshTokenExpirationMs;
        this.jwtIssuer = jwtIssuer;
        this.securityMetricsService = securityMetricsService;
    }

    /**
     * Generate JWT access token from authentication
     * @param authentication the authentication object
     * @return JWT token string
     */
    public String generateAccessToken(Authentication authentication) {
        TollUserPrincipal userPrincipal = (TollUserPrincipal) authentication.getPrincipal();
        return generateAccessToken(userPrincipal);
    }

    /**
     * Generate JWT access token from user principal with detailed logging
     * @param userPrincipal the user principal
     * @return JWT token string
     */
    public String generateTokenWithLogging(TollUserPrincipal userPrincipal) {
        log.debug("Generating token for user: {} with type: {} and roles: {}", 
                 userPrincipal.getUserId(), userPrincipal.getUserType(), userPrincipal.getAuthorities());
        
        String token = generateAccessToken(userPrincipal);
        
        log.debug("Token generated successfully for user: {}, expires in: {} ms", 
                 userPrincipal.getUserId(), jwtExpirationMs);
        
        return token;
    }

    /**
     * Generate JWT access token from user principal
     * @param userPrincipal the user principal
     * @return JWT token string
     */
    public String generateAccessToken(TollUserPrincipal userPrincipal) {
        if (userPrincipal.getSessionId() == null) userPrincipal.setSessionId(java.util.UUID.randomUUID());
        Instant now = Instant.now();
        Instant expiryDate = now.plus(jwtExpirationMs, ChronoUnit.MILLIS);

        List<String> authorities = userPrincipal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());

        return Jwts.builder()
                .subject(userPrincipal.getUserId())
                .claim("email", userPrincipal.getEmail())
                .claim("firstName", userPrincipal.getFirstName())
                .claim("lastName", userPrincipal.getLastName())
                .claim("authorities", authorities)
                .claim("userType", userPrincipal.getUserType())
                .claim("sessionId", userPrincipal.getSessionId().toString())
                .claim("userSessionEpoch", userPrincipal.getUserSessionEpoch() == null ? null : userPrincipal.getUserSessionEpoch().toString())
                .claim("vehicleId", userPrincipal.getVehicleId())
                .claim("deviceCredentialVersion", userPrincipal.getDeviceCredentialVersion())
                .claim("verified", userPrincipal.isFullyVerified())
                .issuer(jwtIssuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiryDate))
                .signWith(secretKey)
                .compact();
    }

    /**
     * Validate JWT token with detailed error reporting
     * @param token the JWT token
     * @return detailed validation result
     */
    public ValidationResult validateTokenWithDetails(String token) {
        long startTime = System.currentTimeMillis();
        Map<String, Object> debugInfo = new HashMap<>();
        String tokenId = token != null && token.length() > 8 ? token.substring(0, 8) : "unknown";
        
        try {
            if (token == null || token.trim().isEmpty()) {
                debugInfo.put("tokenLength", 0);
                debugInfo.put("tokenPresent", false);
                
                long duration = System.currentTimeMillis() - startTime;
                securityMetricsService.recordJwtValidationFailure(tokenId, "TOKEN_MISSING", null, duration);
                
                return ValidationResult.failure("TOKEN_MISSING", "Token is null or empty", debugInfo);
            }
            
            debugInfo.put("tokenLength", token.length());
            debugInfo.put("tokenPresent", true);
            debugInfo.put("tokenPrefix", token.length() > 20 ? token.substring(0, 20) + "..." : token);
            
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            
            // Add token information to debug info
            debugInfo.put("subject", claims.getSubject());
            debugInfo.put("issuer", claims.getIssuer());
            debugInfo.put("issuedAt", claims.getIssuedAt());
            debugInfo.put("expiration", claims.getExpiration());
            debugInfo.put("authorities", claims.get("authorities"));
            debugInfo.put("userType", claims.get("userType"));
            debugInfo.put("verified", claims.get("verified"));
            
            long duration = System.currentTimeMillis() - startTime;
            securityMetricsService.recordJwtValidationSuccess(tokenId, claims.getSubject(), duration);
            
            log.debug("Token validation successful for user: {}", claims.getSubject());
            return ValidationResult.success();
            
        } catch (SecurityException ex) {
            debugInfo.put("errorType", "SECURITY_EXCEPTION");
            debugInfo.put("errorDetails", ex.getMessage());
            
            long duration = System.currentTimeMillis() - startTime;
            securityMetricsService.recordJwtValidationFailure(tokenId, "INVALID_SIGNATURE", null, duration);
            
            log.warn("Invalid JWT signature: {}", ex.getMessage());
            return ValidationResult.failure("INVALID_SIGNATURE", "Invalid JWT signature: " + ex.getMessage(), debugInfo);
            
        } catch (MalformedJwtException ex) {
            debugInfo.put("errorType", "MALFORMED_JWT");
            debugInfo.put("errorDetails", ex.getMessage());
            
            long duration = System.currentTimeMillis() - startTime;
            securityMetricsService.recordJwtValidationFailure(tokenId, "MALFORMED", null, duration);
            log.warn("Invalid JWT token: {}", ex.getMessage());
            return ValidationResult.failure("MALFORMED_TOKEN", "Invalid JWT token format: " + ex.getMessage(), debugInfo);
            
        } catch (ExpiredJwtException ex) {
            debugInfo.put("errorType", "EXPIRED_JWT");
            debugInfo.put("errorDetails", ex.getMessage());
            debugInfo.put("expiredAt", ex.getClaims().getExpiration());
            debugInfo.put("currentTime", new Date());
            
            long duration = System.currentTimeMillis() - startTime;
            securityMetricsService.recordJwtValidationFailure(tokenId, "EXPIRED", null, duration);
            
            log.warn("Expired JWT token: {}", ex.getMessage());
            return ValidationResult.failure("TOKEN_EXPIRED", "JWT token has expired: " + ex.getMessage(), debugInfo);
            
        } catch (UnsupportedJwtException ex) {
            debugInfo.put("errorType", "UNSUPPORTED_JWT");
            debugInfo.put("errorDetails", ex.getMessage());
            
            long duration = System.currentTimeMillis() - startTime;
            securityMetricsService.recordJwtValidationFailure(tokenId, "UNSUPPORTED", null, duration);
            
            log.warn("Unsupported JWT token: {}", ex.getMessage());
            return ValidationResult.failure("UNSUPPORTED_TOKEN", "Unsupported JWT token: " + ex.getMessage(), debugInfo);
            
        } catch (IllegalArgumentException ex) {
            debugInfo.put("errorType", "ILLEGAL_ARGUMENT");
            debugInfo.put("errorDetails", ex.getMessage());
            
            long duration = System.currentTimeMillis() - startTime;
            securityMetricsService.recordJwtValidationFailure(tokenId, "ILLEGAL_ARGUMENT", null, duration);
            
            log.warn("JWT claims string is empty: {}", ex.getMessage());
            return ValidationResult.failure("EMPTY_CLAIMS", "JWT claims string is empty: " + ex.getMessage(), debugInfo);
            
        } catch (Exception ex) {
            debugInfo.put("errorType", "UNEXPECTED_ERROR");
            debugInfo.put("errorDetails", ex.getMessage());
            debugInfo.put("exceptionClass", ex.getClass().getSimpleName());
            
            long duration = System.currentTimeMillis() - startTime;
            securityMetricsService.recordJwtValidationFailure(tokenId, "VALIDATION_ERROR", null, duration);
            
            log.error("Unexpected error validating JWT token: {}", ex.getMessage(), ex);
            return ValidationResult.failure("VALIDATION_ERROR", "Unexpected error during token validation: " + ex.getMessage(), debugInfo);
        }
    }

    /**
     * Extract roles from JWT token with validation
     * @param token the JWT token
     * @return list of roles with validation
     */
    @SuppressWarnings("unchecked")
    public List<String> extractRolesWithValidation(String token) {
        try {
            ValidationResult validation = validateTokenWithDetails(token);
            if (!validation.isValid()) {
                log.warn("Cannot extract roles from invalid token: {}", validation.getErrorMessage());
                return List.of(); // Return empty list for invalid tokens
            }
            
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            
            Object authoritiesObj = claims.get("authorities");
            if (authoritiesObj == null) {
                log.warn("Token for user {} has no authorities claim", claims.getSubject());
                return List.of(); // Fallback to empty roles
            }
            
            if (!(authoritiesObj instanceof List)) {
                log.warn("Token for user {} has invalid authorities format: {}", 
                        claims.getSubject(), authoritiesObj.getClass().getSimpleName());
                return List.of(); // Fallback to empty roles
            }
            
            List<String> authorities = (List<String>) authoritiesObj;
            
            // Validate role format
            List<String> validRoles = authorities.stream()
                    .filter(role -> role != null && !role.trim().isEmpty())
                    .filter(role -> role.startsWith("ROLE_") || !role.contains(" "))
                    .collect(Collectors.toList());
            
            if (validRoles.size() != authorities.size()) {
                log.warn("Token for user {} had {} invalid roles filtered out", 
                        claims.getSubject(), authorities.size() - validRoles.size());
            }
            
            log.debug("Extracted {} valid roles for user {}: {}", 
                     validRoles.size(), claims.getSubject(), validRoles);
            
            return validRoles;
            
        } catch (Exception e) {
            log.error("Error extracting roles from token: {}", e.getMessage());
            return List.of(); // Fallback to empty roles on any error
        }
    }

    /**
     * Check token health with comprehensive status information
     * @param token the JWT token
     * @return token health status
     */
    public TokenHealthStatus checkTokenHealth(String token) {
        try {
            ValidationResult validation = validateTokenWithDetails(token);
            
            if (!validation.isValid()) {
                return TokenHealthStatus.unhealthy(validation.getErrorCode(), validation.getErrorMessage());
            }
            
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            
            String userId = claims.getSubject();
            String userType = claims.get("userType", String.class);
            Date issuedAt = claims.getIssuedAt();
            Date expiresAt = claims.getExpiration();
            long remainingMs = expiresAt.getTime() - System.currentTimeMillis();
            
            @SuppressWarnings("unchecked")
            List<String> authorities = claims.get("authorities", List.class);
            int roleCount = authorities != null ? authorities.size() : 0;
            
            LocalDateTime issuedAtLocal = issuedAt.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
            LocalDateTime expiresAtLocal = expiresAt.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
            
            TokenHealthStatus status = TokenHealthStatus.healthy(
                    userId, userType, issuedAtLocal, expiresAtLocal, remainingMs, roleCount);
            
            // Add claims information
            Map<String, Object> claimsMap = new HashMap<>();
            claimsMap.put("email", claims.get("email"));
            claimsMap.put("firstName", claims.get("firstName"));
            claimsMap.put("lastName", claims.get("lastName"));
            claimsMap.put("verified", claims.get("verified"));
            claimsMap.put("authorities", authorities);
            status.setClaims(claimsMap);
            
            return status;
            
        } catch (Exception e) {
            log.error("Error checking token health: {}", e.getMessage());
            return TokenHealthStatus.unhealthy("HEALTH_CHECK_ERROR", "Error checking token health: " + e.getMessage());
        }
    }

    /**
     * Generate refresh token
     * @param userId the user ID
     * @return refresh token string
     */
    public String generateRefreshToken(String userId) {
        Instant now = Instant.now();
        Instant expiryDate = now.plus(refreshTokenExpirationMs, ChronoUnit.MILLIS);

        return Jwts.builder()
                .subject(userId)
                .claim("tokenType", "refresh")
                .issuer(jwtIssuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiryDate))
                .signWith(secretKey)
                .compact();
    }

    /**
     * Generate refresh token with user type information
     * @param userPrincipal the user principal
     * @return refresh token string
     */
    public String generateRefreshToken(TollUserPrincipal userPrincipal) {
        if (userPrincipal.getSessionId() == null) userPrincipal.setSessionId(java.util.UUID.randomUUID());
        Instant now = Instant.now();
        Instant expiryDate = now.plus(refreshTokenExpirationMs, ChronoUnit.MILLIS);

        return Jwts.builder()
                .subject(userPrincipal.getUserId())
                .claim("tokenType", "refresh")
                .claim("sessionId", userPrincipal.getSessionId().toString())
                .claim("userSessionEpoch", userPrincipal.getUserSessionEpoch() == null ? null : userPrincipal.getUserSessionEpoch().toString())
                .claim("userType", userPrincipal.getUserType())
                .claim("vehicleId", userPrincipal.getVehicleId())
                .claim("deviceCredentialVersion", userPrincipal.getDeviceCredentialVersion())
                .issuer(jwtIssuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiryDate))
                .signWith(secretKey)
                .compact();
    }

    /**
     * Get user ID from JWT token
     * @param token the JWT token
     * @return user ID
     */
    public String getUserIdFromToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            
            return claims.getSubject();
        } catch (Exception e) {
            log.error("Error extracting user ID from token: {}", e.getMessage());
            throw new RuntimeException("Invalid token", e);
        }
    }

    /**
     * Get user email from JWT token
     * @param token the JWT token
     * @return user email
     */
    public String getEmailFromToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        
        return claims.get("email", String.class);
    }

    /**
     * Get authorities from JWT token
     * @param token the JWT token
     * @return list of authority strings
     */
    @SuppressWarnings("unchecked")
    public List<String> getAuthoritiesFromToken(String token) {
        return extractRolesWithValidation(token);
    }

    /**
     * Get user type from JWT token
     * @param token the JWT token
     * @return user type
     */
    public String getUserTypeFromToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        
        return claims.get("userType", String.class);
    }

    /**
     * Validate JWT token
     * @param token the JWT token
     * @return true if token is valid
     */
    public boolean validateToken(String token) {
        ValidationResult result = validateTokenWithDetails(token);
        return result.isValid();
    }

    /**
     * Check if token is expired
     * @param token the JWT token
     * @return true if token is expired
     */
    public boolean isTokenExpired(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            
            return claims.getExpiration().before(new Date());
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Get token expiration date
     * @param token the JWT token
     * @return expiration date
     */
    public Date getExpirationDateFromToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        
        return claims.getExpiration();
    }

    /**
     * Check if token can be refreshed
     * @param token the JWT token
     * @return true if token can be refreshed
     */
    public boolean canTokenBeRefreshed(String token) {
        try {
            // Check if it's a valid token structure first
            ValidationResult validation = validateTokenWithDetails(token);
            
            // Allow refresh for expired tokens but not for other validation failures
            if (!validation.isValid() && !"TOKEN_EXPIRED".equals(validation.getErrorCode())) {
                log.debug("Token cannot be refreshed due to validation error: {}", validation.getErrorCode());
                return false;
            }
            
            // For expired tokens, we can still parse claims to check if it's refreshable
            Claims claims;
            try {
                claims = Jwts.parser()
                        .verifyWith(secretKey)
                        .build()
                        .parseSignedClaims(token)
                        .getPayload();
            } catch (ExpiredJwtException ex) {
                claims = ex.getClaims();
            }
            
            // Don't allow refreshing refresh tokens
            String tokenType = claims.get("tokenType", String.class);
            if ("refresh".equals(tokenType)) {
                log.debug("Cannot refresh a refresh token");
                return false;
            }
            
            // Check if token is not too old (within refresh window)
            Date issuedAt = claims.getIssuedAt();
            if (issuedAt != null) {
                long tokenAge = System.currentTimeMillis() - issuedAt.getTime();
                long maxRefreshAge = refreshTokenExpirationMs; // Use refresh token expiration as max age
                
                if (tokenAge > maxRefreshAge) {
                    log.debug("Token is too old to refresh: {} ms old", tokenAge);
                    return false;
                }
            }
            
            return true;
            
        } catch (Exception e) {
            log.debug("Error checking if token can be refreshed: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Refresh JWT token
     * @param token the expired JWT token
     * @return new JWT token
     */
    public String refreshToken(String token) {
        try {
            // Parse the token even if expired to get claims
            Claims claims;
            try {
                claims = Jwts.parser()
                        .verifyWith(secretKey)
                        .build()
                        .parseSignedClaims(token)
                        .getPayload();
            } catch (ExpiredJwtException ex) {
                // Token is expired but we can still get claims for refresh
                claims = ex.getClaims();
                log.debug("Refreshing expired token for user: {}", claims.getSubject());
            }

            // Validate that this is not a refresh token being used as access token
            String tokenType = claims.get("tokenType", String.class);
            if ("refresh".equals(tokenType)) {
                throw new RuntimeException("Cannot refresh a refresh token");
            }

            // Preserve all original claims
            String userId = claims.getSubject();
            String email = claims.get("email", String.class);
            String firstName = claims.get("firstName", String.class);
            String lastName = claims.get("lastName", String.class);
            String userType = claims.get("userType", String.class);
            Boolean verified = claims.get("verified", Boolean.class);
            
            @SuppressWarnings("unchecked")
            List<String> authorities = claims.get("authorities", List.class);

            // Validate essential claims
            if (userId == null || userId.trim().isEmpty()) {
                throw new RuntimeException("Cannot refresh token without valid user ID");
            }
            
            if (authorities == null) {
                authorities = List.of();
                log.warn("Refreshing token for user {} with no authorities", userId);
            }

            Instant now = Instant.now();
            Instant expiryDate = now.plus(jwtExpirationMs, ChronoUnit.MILLIS);

            String refreshedToken = Jwts.builder()
                    .subject(userId)
                    .claim("email", email)
                    .claim("firstName", firstName)
                    .claim("lastName", lastName)
                    .claim("authorities", authorities)
                    .claim("userType", userType)
                    .claim("sessionId", claims.get("sessionId", String.class))
                    .claim("userSessionEpoch", claims.get("userSessionEpoch", String.class))
                    .claim("vehicleId", claims.get("vehicleId", String.class))
                    .claim("deviceCredentialVersion", claims.get("deviceCredentialVersion", String.class))
                    .claim("verified", verified != null ? verified : false)
                    .issuer(jwtIssuer)
                    .issuedAt(Date.from(now))
                    .expiration(Date.from(expiryDate))
                    .signWith(secretKey)
                    .compact();

            log.debug("Token refreshed successfully for user: {} with type: {}", userId, userType);
            return refreshedToken;
            
        } catch (Exception e) {
            log.error("Error refreshing token: {}", e.getMessage());
            throw new RuntimeException("Unable to refresh token: " + e.getMessage(), e);
        }
    }

    /**
     * Refresh token from user principal (for device and admin tokens)
     * @param userPrincipal the user principal
     * @return new JWT token
     */
    public String refreshTokenFromPrincipal(TollUserPrincipal userPrincipal) {
        try {
            log.debug("Refreshing token from principal for user: {} with type: {}", 
                     userPrincipal.getUserId(), userPrincipal.getUserType());
            
            return generateAccessToken(userPrincipal);
            
        } catch (Exception e) {
            log.error("Error refreshing token from principal: {}", e.getMessage());
            throw new RuntimeException("Unable to refresh token from principal: " + e.getMessage(), e);
        }
    }

    /**
     * Validate refresh token and extract user information
     * @param refreshToken the refresh token
     * @return user ID if valid, null otherwise
     */
    public String validateRefreshToken(String refreshToken) {
        try {
            ValidationResult validation = validateTokenWithDetails(refreshToken);
            if (!validation.isValid()) {
                log.warn("Invalid refresh token: {}", validation.getErrorMessage());
                return null;
            }
            
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(refreshToken)
                    .getPayload();
            
            String tokenType = claims.get("tokenType", String.class);
            if (!"refresh".equals(tokenType)) {
                log.warn("Token is not a refresh token: {}", tokenType);
                return null;
            }
            
            return claims.getSubject();
            
        } catch (Exception e) {
            log.error("Error validating refresh token: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Extract token from Authorization header
     * @param authHeader the Authorization header value
     * @return JWT token or null if not found
     */
    public String extractTokenFromHeader(String authHeader) {
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }

    /**
     * Check whether a valid, signed token is a refresh token.
     * @param token the JWT token
     * @return true only for a valid refresh token
     */
    public boolean isRefreshToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            
            String tokenType = claims.get("tokenType", String.class);
            return "refresh".equals(tokenType);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Get remaining token validity in milliseconds
     * @param token the JWT token
     * @return remaining validity in milliseconds
     */
    public long getRemainingValidity(String token) {
        try {
            Date expirationDate = getExpirationDateFromToken(token);
            return expirationDate.getTime() - System.currentTimeMillis();
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Create user principal from token
     * @param token the JWT token
     * @return user principal
     */
    public TollUserPrincipal createUserPrincipalFromToken(String token) {
        try {
            // First validate the token
            ValidationResult validation = validateTokenWithDetails(token);
            if (!validation.isValid()) {
                log.error("Cannot create user principal from invalid token: {}", validation.getErrorMessage());
                throw new RuntimeException("Invalid token: " + validation.getErrorMessage());
            }
            
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String userId = claims.getSubject();
            String email = claims.get("email", String.class);
            String firstName = claims.get("firstName", String.class);
            String lastName = claims.get("lastName", String.class);
            String userType = claims.get("userType", String.class);
            String vehicleId = claims.get("vehicleId", String.class);
            String deviceCredentialVersion = claims.get("deviceCredentialVersion", String.class);
            String sessionId = claims.get("sessionId", String.class);
            String userSessionEpoch = claims.get("userSessionEpoch", String.class);
            Boolean verified = claims.get("verified", Boolean.class);

            if (userId == null || userId.trim().isEmpty()) {
                throw new RuntimeException("Token does not contain valid user ID");
            }

            // Use enhanced role extraction with validation
            List<String> authorities = extractRolesWithValidation(token);
            
            // Check if this is a refresh token and handle accordingly
            String tokenType = claims.get("tokenType", String.class);
            if ("refresh".equals(tokenType)) {
                // For refresh tokens, we need to reconstruct the authorities based on user type
                if ("DEVICE".equals(userType)) {
                    authorities = List.of("ROLE_DEVICE");
                } else if ("ADMIN".equals(userType)) {
                    authorities = List.of("ROLE_ADMIN", "ROLE_USER");
                } else if ("USER".equals(userType)) {
                    authorities = List.of("ROLE_USER");
                } else {
                    // Fallback: try to determine from existing authorities or default to USER
                    if (authorities.isEmpty()) {
                        authorities = List.of("ROLE_USER");
                        if (userType == null) {
                            userType = "USER";
                        }
                    }
                }
                log.debug("Reconstructed authorities for refresh token: {}", authorities);
            }
            
            // Provide fallback for missing user type
            if (userType == null || userType.trim().isEmpty()) {
                userType = determineUserTypeFromRoles(authorities);
                log.warn("Token for user {} missing userType, inferred as: {}", userId, userType);
            }
            
            // Provide fallback for missing verification status
            if (verified == null) {
                verified = false;
                log.warn("Token for user {} missing verification status, defaulting to false", userId);
            }

            log.debug("Created user principal for user: {} with type: {} and {} authorities", 
                     userId, userType, authorities.size());

            // Import UserStatus for proper status handling
            com.example.tollTool.entity.UserStatus status = com.example.tollTool.entity.UserStatus.ACTIVE;
            
            // Set appropriate verification status based on user type
            boolean emailVerified = false;
            boolean phoneVerified = false;
            
            if ("DEVICE".equals(userType)) {
                // Devices are considered verified if they have a valid token
                emailVerified = false; // Devices don't have email
                phoneVerified = false; // Devices don't have phone
                verified = true; // Devices are considered verified if authenticated
            } else if ("ADMIN".equals(userType)) {
                // Admins are typically fully verified
                emailVerified = true;
                phoneVerified = true;
                verified = true;
            } else {
                // For regular users, use the verified status from token
                emailVerified = verified;
                phoneVerified = verified;
            }

            return TollUserPrincipal.builder()
                    .userId(userId)
                    .vehicleId(vehicleId)
                    .sessionId(sessionId == null ? null : java.util.UUID.fromString(sessionId))
                    .userSessionEpoch(userSessionEpoch == null ? null : java.util.UUID.fromString(userSessionEpoch))
                    .deviceCredentialVersion(deviceCredentialVersion)
                    .email(email)
                    .firstName(firstName)
                    .lastName(lastName)
                    .userType(userType)
                    .status(status) // Set status to ACTIVE for valid tokens
                    .emailVerified(emailVerified)
                    .phoneVerified(phoneVerified)
                    .fullyVerified(verified)
                    .authorities(authorities)
                    .build();
        } catch (Exception e) {
            log.error("Error creating user principal from token: {}", e.getMessage());
            throw new RuntimeException("Invalid token", e);
        }
    }
    
    /**
     * Determine user type from roles when not explicitly set
     * @param authorities list of authority strings
     * @return inferred user type
     */
    private String determineUserTypeFromRoles(List<String> authorities) {
        if (authorities.contains("ROLE_ADMIN")) {
            return "ADMIN";
        } else if (authorities.contains("ROLE_DEVICE")) {
            return "DEVICE";
        } else if (authorities.contains("ROLE_USER")) {
            return "USER";
        } else {
            log.warn("Cannot determine user type from authorities: {}, defaulting to USER", authorities);
            return "USER";
        }
    }
}
