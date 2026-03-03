package com.example.tollTool.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.util.List;

public class ExternalSystemSecurityInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(ExternalSystemSecurityInterceptor.class);

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, 
                                      ClientHttpRequestExecution execution) throws IOException {
        
        // Add security headers
        addSecurityHeaders(request);
        
        // Validate request security
        if (!validateRequestSecurity(request)) {
            logger.error("Security validation failed for external request to: {}", request.getURI());
            throw new SecurityException("External request security validation failed");
        }
        
        return execution.execute(request, body);
    }

    private void addSecurityHeaders(HttpRequest request) {
        // Add User-Agent header
        if (!request.getHeaders().containsKey("User-Agent")) {
            request.getHeaders().add("User-Agent", "TollSystem/1.0");
        }
        
        // Add Accept header
        if (!request.getHeaders().containsKey("Accept")) {
            request.getHeaders().add("Accept", "application/json");
        }
        
        // Add Content-Type for POST/PUT requests
        if (("POST".equals(request.getMethod().name()) || "PUT".equals(request.getMethod().name())) 
            && !request.getHeaders().containsKey("Content-Type")) {
            request.getHeaders().add("Content-Type", "application/json");
        }
        
        // Add request ID for tracking
        String requestId = "REQ_" + System.currentTimeMillis() + "_" + (int)(Math.random() * 1000);
        request.getHeaders().add("X-Request-ID", requestId);
    }

    private boolean validateRequestSecurity(HttpRequest request) {
        // Validate HTTPS for production
        String scheme = request.getURI().getScheme();
        if (!"https".equals(scheme) && !"http".equals(scheme)) {
            logger.warn("Invalid scheme for external request: {}", scheme);
            return false;
        }
        
        // Validate required security headers are present
        if (!hasRequiredSecurityHeaders(request)) {
            logger.warn("Missing required security headers for external request");
            return false;
        }
        
        // Validate URL is in allowed domains
        if (!isAllowedDomain(request.getURI().getHost())) {
            logger.warn("Request to unauthorized domain: {}", request.getURI().getHost());
            return false;
        }
        
        return true;
    }

    private boolean hasRequiredSecurityHeaders(HttpRequest request) {
        // Check for API key or authentication headers
        return request.getHeaders().containsKey("X-API-Key") || 
               request.getHeaders().containsKey("Authorization") ||
               request.getHeaders().containsKey("X-Client-ID");
    }

    private boolean isAllowedDomain(String host) {
        if (host == null) {
            return false;
        }
        
        // List of allowed domains for external calls
        List<String> allowedDomains = List.of(
            "api.rto.gov.in",
            "rto.gov.in",
            "api.gov.in",
            "gov.in",
            "localhost", // For development
            "127.0.0.1"  // For development
        );
        
        return allowedDomains.stream().anyMatch(domain -> 
            host.equals(domain) || host.endsWith("." + domain));
    }
}