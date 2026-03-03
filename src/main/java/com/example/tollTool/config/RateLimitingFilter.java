package com.example.tollTool.config;

import com.example.tollTool.service.RateLimitingService;
import com.example.tollTool.service.SecurityAuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Filter for API rate limiting and request validation.
 * Applies different rate limits based on request type and endpoint.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimitingService rateLimitingService;
    private final SecurityAuditService securityAuditService;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, 
                                  HttpServletResponse response, 
                                  FilterChain filterChain) throws ServletException, IOException {

        String requestURI = request.getRequestURI();
        String clientIp = getClientIpAddress(request);
        String method = request.getMethod();

        // Skip rate limiting for health checks and static resources
        if (shouldSkipRateLimit(requestURI)) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean isAllowed = checkRateLimit(request, clientIp, requestURI);

        if (!isAllowed) {
            // Log security event
            securityAuditService.logSecurityEvent(
                "RATE_LIMIT_EXCEEDED",
                clientIp,
                requestURI,
                "Rate limit exceeded for " + method + " " + requestURI,
                request.getHeader("User-Agent")
            );

            // Return rate limit exceeded response
            sendRateLimitExceededResponse(response);
            return;
        }

        // Continue with the request
        filterChain.doFilter(request, response);
    }

    /**
     * Checks rate limit based on request type and endpoint.
     */
    private boolean checkRateLimit(HttpServletRequest request, String clientIp, String requestURI) {
        try {
            // GPS endpoint rate limiting
            if (requestURI.startsWith("/api/gps/")) {
                String vehicleId = extractVehicleId(request);
                if (vehicleId != null) {
                    return rateLimitingService.isGpsRequestAllowed(vehicleId);
                }
                return rateLimitingService.isApiRequestAllowed(clientIp);
            }

            // Authentication endpoint rate limiting
            if (requestURI.startsWith("/api/auth/")) {
                return rateLimitingService.isAuthRequestAllowed(clientIp);
            }

            // Payment endpoint rate limiting
            if (requestURI.startsWith("/api/payment/")) {
                String userId = extractUserId(request);
                if (userId != null) {
                    return rateLimitingService.isPaymentRequestAllowed(userId);
                }
                return rateLimitingService.isApiRequestAllowed(clientIp);
            }

            // General API rate limiting
            return rateLimitingService.isApiRequestAllowed(clientIp);

        } catch (Exception e) {
            log.error("Error checking rate limit", e);
            // In case of error, allow the request (fail open)
            return true;
        }
    }

    /**
     * Extracts vehicle ID from request parameters or headers.
     */
    private String extractVehicleId(HttpServletRequest request) {
        // Try to get vehicle ID from various sources
        String vehicleId = request.getParameter("vehicleId");
        if (vehicleId == null) {
            vehicleId = request.getHeader("X-Vehicle-ID");
        }
        if (vehicleId == null) {
            // Extract from path if it's a path variable
            String path = request.getRequestURI();
            String[] pathParts = path.split("/");
            for (int i = 0; i < pathParts.length - 1; i++) {
                if ("vehicle".equals(pathParts[i]) && i + 1 < pathParts.length) {
                    vehicleId = pathParts[i + 1];
                    break;
                }
            }
        }
        return vehicleId;
    }

    /**
     * Extracts user ID from request (usually from JWT token or session).
     */
    private String extractUserId(HttpServletRequest request) {
        // This would typically extract from JWT token or session
        // For now, use a header or parameter
        String userId = request.getHeader("X-User-ID");
        if (userId == null) {
            userId = request.getParameter("userId");
        }
        return userId;
    }

    /**
     * Gets the real client IP address, considering proxies.
     */
    private String getClientIpAddress(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }

        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp;
        }

        return request.getRemoteAddr();
    }

    /**
     * Determines if rate limiting should be skipped for this request.
     */
    private boolean shouldSkipRateLimit(String requestURI) {
        return requestURI.startsWith("/actuator/health") ||
               requestURI.startsWith("/actuator/prometheus") ||
               requestURI.startsWith("/swagger-ui") ||
               requestURI.startsWith("/v3/api-docs") ||
               requestURI.endsWith(".css") ||
               requestURI.endsWith(".js") ||
               requestURI.endsWith(".ico");
    }

    /**
     * Sends a rate limit exceeded response.
     */
    private void sendRateLimitExceededResponse(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);

        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("error", "Rate limit exceeded");
        errorResponse.put("message", "Too many requests. Please try again later.");
        errorResponse.put("status", HttpStatus.TOO_MANY_REQUESTS.value());
        errorResponse.put("timestamp", System.currentTimeMillis());

        String jsonResponse = objectMapper.writeValueAsString(errorResponse);
        response.getWriter().write(jsonResponse);
    }
}