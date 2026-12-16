package com.example.tollTool.config;

import com.example.tollTool.service.JwtAuthenticationService;
import com.example.tollTool.service.SecurityLoggingService;
import com.example.tollTool.service.TollUserPrincipal;
import com.example.tollTool.service.ValidationResult;
import com.example.tollTool.service.SessionRevocationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Enhanced JWT Authentication Filter that processes JWT tokens from HTTP requests.
 * Validates tokens and sets up Spring Security authentication context with improved
 * error handling, logging, and request tracking using the SecurityLoggingService.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtAuthenticationService jwtAuthenticationService;
    private final SecurityLoggingService securityLoggingService;
    private final SessionRevocationService sessionRevocationService;

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, 
                                  @NonNull HttpServletResponse response, 
                                  @NonNull FilterChain filterChain) throws ServletException, IOException {
        
        long startTime = System.currentTimeMillis();
        
        // Set up request correlation context
        String requestId = securityLoggingService.setupRequestContext(request, null, null);
        
        securityLoggingService.logDebug("Processing JWT authentication filter", Map.of(
            "requestId", requestId,
            "method", request.getMethod(),
            "uri", request.getRequestURI(),
            "hasAuthHeader", request.getHeader("Authorization") != null
        ));
        
        try {
            String jwt = extractJwtFromRequest(request);
            
            if (StringUtils.hasText(jwt)) {
                securityLoggingService.logDebug("JWT token found, validating", Map.of(
                    "requestId", requestId,
                    "tokenLength", jwt.length()
                ));
                
                long validationStartTime = System.currentTimeMillis();
                
                // Use enhanced validation with detailed error reporting
                ValidationResult validation = jwtAuthenticationService.validateTokenWithDetails(jwt);
                
                long validationTime = System.currentTimeMillis() - validationStartTime;
                
                // Log JWT validation result
                securityLoggingService.logJwtValidation(
                    extractTokenId(jwt), 
                    validation, 
                    validationTime,
                    Map.of("requestId", requestId)
                );
                
                if (validation.isValid() && !jwtAuthenticationService.isRefreshToken(jwt)) {
                    // Create user principal from token
                    TollUserPrincipal userPrincipal = jwtAuthenticationService.createUserPrincipalFromToken(jwt);
                    if (sessionRevocationService.isRevoked(userPrincipal)) {
                        throw new org.springframework.security.authentication.BadCredentialsException("Session is revoked or missing");
                    }
                    
                    // Update request context with user information
                    MDC.put("userId", userPrincipal.getUserId());
                    MDC.put("userType", userPrincipal.getUserType());
                    
                    // Set authentication context
                    setAuthenticationContext(userPrincipal, request);
                    
                    // Log successful authentication
                    securityLoggingService.logAuthenticationAttempt(
                        userPrincipal.getUserId(),
                        userPrincipal.getUserType(),
                        true,
                        null,
                        Map.of(
                            "requestId", requestId,
                            "roles", userPrincipal.getAuthorities().toString(),
                            "validationTimeMs", validationTime
                        )
                    );
                    
                    securityLoggingService.logDebug("Authentication successful", Map.of(
                        "requestId", requestId,
                        "userId", userPrincipal.getUserId(),
                        "userType", userPrincipal.getUserType(),
                        "roles", userPrincipal.getAuthorities().toString()
                    ));
                } else if (validation.isValid()) {
                    securityLoggingService.logDebug("Refresh token cannot be used for request authentication", Map.of(
                            "requestId", requestId));
                    SecurityContextHolder.clearContext();
                } else {
                    securityLoggingService.logDebug("JWT validation failed", Map.of(
                        "requestId", requestId,
                        "errorCode", validation.getErrorCode(),
                        "errorMessage", validation.getErrorMessage(),
                        "debugInfo", validation.getDebugInfo()
                    ));
                    
                    // Clear security context on validation failure
                    SecurityContextHolder.clearContext();
                }
            } else {
                securityLoggingService.logDebug("No JWT token found in request", Map.of(
                    "requestId", requestId
                ));
            }
        } catch (Exception ex) {
            securityLoggingService.logSecurityEvent(
                "JWT_FILTER_ERROR",
                String.format("Authentication error for request %s: %s", requestId, ex.getMessage()),
                Map.of(
                    "requestId", requestId,
                    "errorType", ex.getClass().getSimpleName(),
                    "errorMessage", String.valueOf(ex.getMessage())
                )
            );
            
            log.error("Authentication error for request [{}]: {}", requestId, ex.getMessage(), ex);
            
            // Clear security context on any error
            SecurityContextHolder.clearContext();
        }

        long processingTime = System.currentTimeMillis() - startTime;
        
        securityLoggingService.logPerformanceMetrics(
            "JWT_AUTHENTICATION_FILTER",
            processingTime,
            Map.of(
                "requestId", requestId,
                "authenticated", SecurityContextHolder.getContext().getAuthentication() != null
            )
        );
        
        securityLoggingService.logDebug("JWT filter completed", Map.of(
            "requestId", requestId,
            "processingTimeMs", processingTime,
            "authenticated", SecurityContextHolder.getContext().getAuthentication() != null
        ));
        
        try {
            filterChain.doFilter(request, response);
        } finally {
            // Clean up request context
            securityLoggingService.clearRequestContext();
        }
    }

    /**
     * Set authentication context for the user
     * @param userPrincipal the user principal
     * @param request the HTTP request
     */
    private void setAuthenticationContext(TollUserPrincipal userPrincipal, HttpServletRequest request) {
        UsernamePasswordAuthenticationToken authentication = 
            new UsernamePasswordAuthenticationToken(
                userPrincipal, 
                null, 
                userPrincipal.getAuthorities()
            );
        
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    /**
     * Generate a unique request ID for tracking
     * @return unique request ID
     */
    private String generateRequestId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * Extract a token ID from JWT for logging (first 8 characters)
     * @param jwt JWT token
     * @return Token ID for logging
     */
    private String extractTokenId(String jwt) {
        if (jwt == null || jwt.length() < 8) {
            return "unknown";
        }
        return jwt.substring(0, 8);
    }

    /**
     * Extract JWT token from request with support for multiple sources
     * @param request the HTTP request
     * @return JWT token or null if not found
     */
    private String extractJwtFromRequest(HttpServletRequest request) {
        // Check Authorization header first
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        
        // Check for token in query parameter (for WebSocket connections)
        String tokenParam = request.getParameter("token");
        if (StringUtils.hasText(tokenParam)) {
            return tokenParam;
        }
        
        // Check for token in custom header (for some mobile apps)
        String customToken = request.getHeader("X-Auth-Token");
        if (StringUtils.hasText(customToken)) {
            return customToken;
        }
        
        return null;
    }

    /**
     * Check if request should be filtered
     * @param request the HTTP request
     * @return true if request should be filtered
     */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();
        
        // Skip JWT filter for public endpoints
        return path.equals("/api/auth/login") ||
               path.equals("/api/auth/register") ||
               path.equals("/api/auth/refresh") ||
               path.equals("/api/auth/forgot-password") ||
               path.equals("/api/auth/reset-password") ||
               path.equals("/api/auth/device") ||
               path.equals("/api/auth/admin") ||
               path.startsWith("/actuator/health") ||
               path.startsWith("/api/toll/health") ||
               path.startsWith("/api/gps/health") ||
               path.startsWith("/api/test/") ||
               path.startsWith("/v3/api-docs") ||
               path.startsWith("/swagger-ui") ||
               path.equals("/favicon.ico") ||
               path.startsWith("/static/") ||
               path.startsWith("/public/");
    }
}
