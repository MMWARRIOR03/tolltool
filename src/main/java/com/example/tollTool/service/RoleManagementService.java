package com.example.tollTool.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for consistent role validation and management across the toll system.
 * Provides centralized role checking, endpoint access validation, and role hierarchy support.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RoleManagementService {

    // Define role hierarchy - higher roles inherit permissions from lower roles
    private static final Map<String, Set<String>> ROLE_HIERARCHY = createRoleHierarchy();
    
    // Define endpoint access rules
    private static final Map<String, Set<String>> ENDPOINT_ACCESS_RULES = createEndpointAccessRules();
    
    private static Map<String, Set<String>> createRoleHierarchy() {
        Map<String, Set<String>> hierarchy = new HashMap<>();
        hierarchy.put("ADMIN", Set.of("ADMIN", "USER"));
        hierarchy.put("USER", Set.of("USER"));
        hierarchy.put("DEVICE", Set.of("DEVICE"));
        return hierarchy;
    }
    
    private static Map<String, Set<String>> createEndpointAccessRules() {
        Map<String, Set<String>> rules = new HashMap<>();
        rules.put("/api/admin/**", Set.of("ADMIN"));
        rules.put("/api/dashboard/**", Set.of("ADMIN"));
        rules.put("/api/reports/**", Set.of("ADMIN"));
        rules.put("/api/users/**", Set.of("USER", "ADMIN"));
        rules.put("/api/mobile/**", Set.of("USER", "ADMIN"));
        rules.put("/api/gps/**", Set.of("DEVICE", "ADMIN"));
        rules.put("/api/toll/**", Set.of("USER", "ADMIN"));
        rules.put("/api/payment/**", Set.of("USER", "ADMIN"));
        rules.put("/api/auth/profile", Set.of("USER", "ADMIN", "DEVICE"));
        rules.put("/api/auth/validate", Set.of("USER", "ADMIN", "DEVICE"));
        rules.put("/api/auth/logout", Set.of("USER", "ADMIN", "DEVICE"));
        rules.put("/api/auth/change-password", Set.of("USER", "ADMIN"));
        return rules;
    }

    // Public endpoints that don't require authentication
    private static final Set<String> PUBLIC_ENDPOINTS = createPublicEndpoints();
    
    private static Set<String> createPublicEndpoints() {
        Set<String> endpoints = new HashSet<>();
        endpoints.add("/api/auth/login");
        endpoints.add("/api/auth/register");
        endpoints.add("/api/auth/refresh");
        endpoints.add("/api/auth/forgot-password");
        endpoints.add("/api/auth/reset-password");
        endpoints.add("/api/auth/device");
        endpoints.add("/api/auth/admin");
        endpoints.add("/api/test/**");
        endpoints.add("/api/toll/health");
        endpoints.add("/api/gps/health");
        endpoints.add("/actuator/health");
        endpoints.add("/actuator/prometheus");
        endpoints.add("/actuator/**");
        endpoints.add("/v3/api-docs/**");
        endpoints.add("/swagger-ui/**");
        endpoints.add("/swagger-ui.html");
        return endpoints;
    }

    /**
     * Check if the authenticated user has the required role.
     * 
     * @param auth the authentication object
     * @param requiredRole the required role (without ROLE_ prefix)
     * @return true if user has the required role
     */
    public boolean hasRequiredRole(Authentication auth, String requiredRole) {
        if (auth == null || requiredRole == null) {
            return false;
        }

        Set<String> userRoles = extractRoles(auth);
        Set<String> effectiveRoles = getEffectiveRoles(userRoles);
        
        boolean hasRole = effectiveRoles.contains(requiredRole.toUpperCase());
        
        log.debug("Role check: user roles={}, required={}, effective={}, result={}", 
                 userRoles, requiredRole, effectiveRoles, hasRole);
        
        return hasRole;
    }

    /**
     * Check if the authenticated user has any of the required roles.
     * 
     * @param auth the authentication object
     * @param requiredRoles the required roles (without ROLE_ prefix)
     * @return true if user has any of the required roles
     */
    public boolean hasAnyRequiredRole(Authentication auth, String... requiredRoles) {
        if (auth == null || requiredRoles == null || requiredRoles.length == 0) {
            return false;
        }

        for (String role : requiredRoles) {
            if (hasRequiredRole(auth, role)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Get all effective roles for the authenticated user (including inherited roles).
     * 
     * @param auth the authentication object
     * @return list of effective role names
     */
    public List<String> getEffectiveRoles(Authentication auth) {
        if (auth == null) {
            return Collections.emptyList();
        }

        Set<String> userRoles = extractRoles(auth);
        Set<String> effectiveRoles = getEffectiveRoles(userRoles);
        
        return new ArrayList<>(effectiveRoles);
    }

    /**
     * Check if the authenticated user can access the specified endpoint.
     * 
     * @param auth the authentication object
     * @param endpoint the endpoint path
     * @param method the HTTP method (optional)
     * @return true if user can access the endpoint
     */
    public boolean canAccessEndpoint(Authentication auth, String endpoint, String method) {
        if (endpoint == null) {
            return false;
        }

        // Check if it's a public endpoint
        if (isPublicEndpoint(endpoint)) {
            log.debug("Endpoint {} is public, allowing access", endpoint);
            return true;
        }

        // If no authentication, deny access to protected endpoints
        if (auth == null) {
            log.debug("No authentication for protected endpoint {}", endpoint);
            return false;
        }

        // Find matching access rule
        Set<String> requiredRoles = findRequiredRolesForEndpoint(endpoint);
        if (requiredRoles.isEmpty()) {
            // If no specific rule found, require authentication (any valid role)
            log.debug("No specific rule for endpoint {}, requiring authentication", endpoint);
            return auth.isAuthenticated();
        }

        // Check if user has any of the required roles
        Set<String> userRoles = extractRoles(auth);
        Set<String> effectiveRoles = getEffectiveRoles(userRoles);
        
        boolean hasAccess = requiredRoles.stream().anyMatch(effectiveRoles::contains);
        
        log.debug("Access check for endpoint {}: required={}, user={}, effective={}, result={}", 
                 endpoint, requiredRoles, userRoles, effectiveRoles, hasAccess);
        
        return hasAccess;
    }

    /**
     * Validate role access for a specific user and endpoint.
     * 
     * @param userId the user ID
     * @param endpoint the endpoint path
     * @return role validation result
     */
    public RoleValidationResult validateRoleAccess(String userId, String endpoint) {
        if (userId == null || endpoint == null) {
            return RoleValidationResult.builder()
                    .valid(false)
                    .errorMessage("Invalid input parameters")
                    .build();
        }

        // Check if it's a public endpoint
        if (isPublicEndpoint(endpoint)) {
            return RoleValidationResult.builder()
                    .valid(true)
                    .message("Public endpoint access allowed")
                    .build();
        }

        // Find required roles for the endpoint
        Set<String> requiredRoles = findRequiredRolesForEndpoint(endpoint);
        if (requiredRoles.isEmpty()) {
            return RoleValidationResult.builder()
                    .valid(true)
                    .message("Endpoint requires authentication only")
                    .requiredRoles(Collections.emptyList())
                    .build();
        }

        return RoleValidationResult.builder()
                .valid(false) // Will be determined by caller based on user's actual roles
                .message("Role validation required")
                .requiredRoles(new ArrayList<>(requiredRoles))
                .endpoint(endpoint)
                .build();
    }

    /**
     * Get the role hierarchy map.
     * 
     * @return map of roles to their inherited roles
     */
    public Map<String, Set<String>> getRoleHierarchy() {
        return new HashMap<>(ROLE_HIERARCHY);
    }

    /**
     * Get endpoint access rules.
     * 
     * @return map of endpoint patterns to required roles
     */
    public Map<String, Set<String>> getEndpointAccessRules() {
        return new HashMap<>(ENDPOINT_ACCESS_RULES);
    }

    /**
     * Check if a role exists in the system.
     * 
     * @param role the role name
     * @return true if role exists
     */
    public boolean isValidRole(String role) {
        if (role == null) {
            return false;
        }
        return ROLE_HIERARCHY.containsKey(role.toUpperCase());
    }

    /**
     * Get all available roles in the system.
     * 
     * @return set of all role names
     */
    public Set<String> getAllRoles() {
        return new HashSet<>(ROLE_HIERARCHY.keySet());
    }

    /**
     * Extract roles from authentication object.
     */
    private Set<String> extractRoles(Authentication auth) {
        if (auth == null || auth.getAuthorities() == null) {
            return Collections.emptySet();
        }

        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring(5)) // Remove "ROLE_" prefix
                .collect(Collectors.toSet());
    }

    /**
     * Get effective roles including inherited roles from hierarchy.
     */
    private Set<String> getEffectiveRoles(Set<String> userRoles) {
        Set<String> effectiveRoles = new HashSet<>();
        
        for (String role : userRoles) {
            Set<String> inheritedRoles = ROLE_HIERARCHY.get(role.toUpperCase());
            if (inheritedRoles != null) {
                effectiveRoles.addAll(inheritedRoles);
            } else {
                // If role not in hierarchy, add it as-is
                effectiveRoles.add(role.toUpperCase());
            }
        }
        
        return effectiveRoles;
    }

    /**
     * Check if an endpoint is public (doesn't require authentication).
     */
    private boolean isPublicEndpoint(String endpoint) {
        return PUBLIC_ENDPOINTS.stream()
                .anyMatch(pattern -> matchesPattern(endpoint, pattern));
    }

    /**
     * Find required roles for an endpoint based on access rules.
     */
    private Set<String> findRequiredRolesForEndpoint(String endpoint) {
        return ENDPOINT_ACCESS_RULES.entrySet().stream()
                .filter(entry -> matchesPattern(endpoint, entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(Collections.emptySet());
    }

    /**
     * Simple pattern matching for endpoint paths.
     * Supports /** wildcard at the end of patterns.
     */
    private boolean matchesPattern(String path, String pattern) {
        if (pattern.equals(path)) {
            return true;
        }
        
        if (pattern.endsWith("/**")) {
            String prefix = pattern.substring(0, pattern.length() - 3);
            return path.startsWith(prefix);
        }
        
        if (pattern.endsWith("/*")) {
            String prefix = pattern.substring(0, pattern.length() - 2);
            return path.startsWith(prefix) && !path.substring(prefix.length()).contains("/");
        }
        
        return false;
    }

    /**
     * Result class for role validation operations.
     */
    public static class RoleValidationResult {
        private final boolean valid;
        private final String message;
        private final String errorMessage;
        private final List<String> requiredRoles;
        private final String endpoint;

        private RoleValidationResult(Builder builder) {
            this.valid = builder.valid;
            this.message = builder.message;
            this.errorMessage = builder.errorMessage;
            this.requiredRoles = builder.requiredRoles;
            this.endpoint = builder.endpoint;
        }

        public boolean isValid() { return valid; }
        public String getMessage() { return message; }
        public String getErrorMessage() { return errorMessage; }
        public List<String> getRequiredRoles() { return requiredRoles; }
        public String getEndpoint() { return endpoint; }

        public static Builder builder() {
            return new Builder();
        }

        public static class Builder {
            private boolean valid;
            private String message;
            private String errorMessage;
            private List<String> requiredRoles = Collections.emptyList();
            private String endpoint;

            public Builder valid(boolean valid) { this.valid = valid; return this; }
            public Builder message(String message) { this.message = message; return this; }
            public Builder errorMessage(String errorMessage) { this.errorMessage = errorMessage; return this; }
            public Builder requiredRoles(List<String> requiredRoles) { this.requiredRoles = requiredRoles; return this; }
            public Builder endpoint(String endpoint) { this.endpoint = endpoint; return this; }

            public RoleValidationResult build() {
                return new RoleValidationResult(this);
            }
        }
    }
}