package com.example.tollTool.config;

import com.example.tollTool.service.TollUserDetailsService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Security configuration for the GPS toll system.
 * Configures JWT-based authentication, CORS, rate limiting, and endpoint security.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
@RequiredArgsConstructor
@Slf4j
public class SecurityConfig {

    private final TollUserDetailsService userDetailsService;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RateLimitingFilter rateLimitingFilter;
    private final Environment environment;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable()) // Disable CSRF for JWT
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authenticationProvider(authenticationProvider())
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterAfter(rateLimitingFilter, JwtAuthenticationFilter.class)
            .authorizeHttpRequests(authz -> authz
                // Public endpoints (no authentication required)
                .requestMatchers("/api/auth/login").permitAll()
                .requestMatchers("/api/auth/register").permitAll()
                .requestMatchers("/api/auth/refresh").permitAll()
                .requestMatchers("/api/auth/forgot-password").permitAll()
                .requestMatchers("/api/auth/reset-password").permitAll()
                .requestMatchers("/api/auth/device").permitAll()
                .requestMatchers("/api/auth/admin").permitAll()
                
                // Health check and monitoring endpoints (public)
                .requestMatchers("/api/test/**").permitAll()
                .requestMatchers("/api/health/ping").permitAll()
                .requestMatchers("/api/toll/health").permitAll()
                .requestMatchers("/api/gps/health").permitAll()
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers("/actuator/prometheus").permitAll()
                .requestMatchers("/actuator/**").hasRole("ADMIN")
                
                // API documentation endpoints (public)
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/operator/**").permitAll()
                
                // Admin endpoints (ADMIN role only)
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/dashboard/**").hasRole("ADMIN")
                .requestMatchers("/api/reports/**").hasRole("ADMIN")
                
                // User endpoints (USER or ADMIN roles)
                .requestMatchers("/api/users/**").hasAnyRole("USER", "ADMIN")
                .requestMatchers("/api/mobile/**").hasAnyRole("USER", "ADMIN")
                
                // GPS endpoints (DEVICE or ADMIN roles)
                .requestMatchers(HttpMethod.GET, "/api/gps/location/history/**").hasAnyRole("USER", "ADMIN")
                .requestMatchers("/api/gps/**").hasAnyRole("DEVICE", "ADMIN")
                
                // Toll processing endpoints (USER or ADMIN roles)
                .requestMatchers("/api/toll/**").hasAnyRole("USER", "ADMIN")
                
                // Payment endpoints (USER or ADMIN roles)
                .requestMatchers("/api/payments/**").hasAnyRole("USER", "ADMIN")
                
                // Protected auth endpoints (require authentication)
                .requestMatchers("/api/auth/profile").hasAnyRole("USER", "ADMIN", "DEVICE")
                .requestMatchers("/api/auth/validate").hasAnyRole("USER", "ADMIN", "DEVICE")
                .requestMatchers("/api/auth/logout").hasAnyRole("USER", "ADMIN", "DEVICE")
                .requestMatchers("/api/auth/change-password").hasAnyRole("USER", "ADMIN")
                
                // All other endpoints require authentication
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(customAuthenticationEntryPoint())
                .accessDeniedHandler(customAccessDeniedHandler())
            );

        return http.build();
    }

    @Bean
    public FilterRegistrationBean<RateLimitingFilter> rateLimitingServletRegistration(RateLimitingFilter filter) {
        FilterRegistrationBean<RateLimitingFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtServletRegistration(JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        
        // Get environment-specific configuration
        String allowedOrigins = environment.getProperty("toll.security.cors.allowed-origins", 
                "http://localhost:3000,http://localhost:8080,http://localhost:4200");
        String allowedMethods = environment.getProperty("toll.security.cors.allowed-methods",
                "GET,POST,PUT,DELETE,OPTIONS,PATCH");
        String allowedHeaders = environment.getProperty("toll.security.cors.allowed-headers",
                "Authorization,Content-Type,X-Requested-With,Accept,Origin,Access-Control-Request-Method,Access-Control-Request-Headers");
        String exposedHeaders = environment.getProperty("toll.security.cors.exposed-headers",
                "Access-Control-Allow-Origin,Access-Control-Allow-Credentials");
        boolean allowCredentials = environment.getProperty("toll.security.cors.allow-credentials", Boolean.class, true);
        long maxAge = environment.getProperty("toll.security.cors.max-age", Long.class, 3600L);
        
        // Configure origins
        if ("*".equals(allowedOrigins.trim())) {
            // Development mode - allow all origins with pattern
            configuration.setAllowedOriginPatterns(Arrays.asList("*"));
            log.warn("CORS: Development mode - allowing all origins with credentials");
        } else {
            // Parse and set specific allowed origins
            ArrayList<String> originsList = new ArrayList<>();
            for (String origin : allowedOrigins.split(",")) {
                String trimmed = origin.trim();
                if (!trimmed.isEmpty()) {
                    originsList.add(trimmed);
                }
            }
            configuration.setAllowedOrigins(originsList);
            log.info("CORS: Allowed origins: {}", originsList);
        }
        
        // Configure methods
        ArrayList<String> methodsList = new ArrayList<>();
        for (String method : allowedMethods.split(",")) {
            String trimmed = method.trim();
            if (!trimmed.isEmpty()) {
                methodsList.add(trimmed);
            }
        }
        configuration.setAllowedMethods(methodsList);
        
        // Configure headers
        if ("*".equals(allowedHeaders.trim())) {
            configuration.setAllowedHeaders(Arrays.asList("*"));
        } else {
            ArrayList<String> headersList = new ArrayList<>();
            for (String header : allowedHeaders.split(",")) {
                String trimmed = header.trim();
                if (!trimmed.isEmpty()) {
                    headersList.add(trimmed);
                }
            }
            configuration.setAllowedHeaders(headersList);
        }
        
        // Configure exposed headers
        if ("*".equals(exposedHeaders.trim())) {
            configuration.setExposedHeaders(Arrays.asList("*"));
        } else {
            ArrayList<String> exposedHeadersList = new ArrayList<>();
            for (String header : exposedHeaders.split(",")) {
                String trimmed = header.trim();
                if (!trimmed.isEmpty()) {
                    exposedHeadersList.add(trimmed);
                }
            }
            configuration.setExposedHeaders(exposedHeadersList);
        }
        
        // Set credentials and cache
        configuration.setAllowCredentials(allowCredentials);
        configuration.setMaxAge(maxAge);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        
        // Log CORS configuration for debugging
        log.info("CORS Configuration - Methods: {}, Credentials: {}, MaxAge: {}s", 
                methodsList, allowCredentials, maxAge);
        
        return source;
    }

    /**
     * Custom authentication entry point for handling 401 Unauthorized responses
     */
    @Bean
    public AuthenticationEntryPoint customAuthenticationEntryPoint() {
        return new AuthenticationEntryPoint() {
            @Override
            public void commence(HttpServletRequest request, 
                               HttpServletResponse response,
                               AuthenticationException authException) throws IOException {
                
                log.warn("Authentication failed for request: {} - {}", 
                        request.getRequestURI(), authException.getMessage());
                
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                
                Map<String, Object> errorResponse = new HashMap<>();
                errorResponse.put("timestamp", LocalDateTime.now().toString());
                errorResponse.put("status", 401);
                errorResponse.put("error", "Unauthorized");
                errorResponse.put("message", "Authentication required");
                errorResponse.put("path", request.getRequestURI());
                
                // Add more specific error details based on the exception
                if (authException.getMessage() != null) {
                    if (authException.getMessage().contains("expired")) {
                        errorResponse.put("details", "Token has expired");
                    } else if (authException.getMessage().contains("invalid")) {
                        errorResponse.put("details", "Invalid token");
                    } else {
                        errorResponse.put("details", "Authentication credentials are missing or invalid");
                    }
                } else {
                    errorResponse.put("details", "Authentication required to access this resource");
                }
                
                ObjectMapper mapper = new ObjectMapper();
                response.getWriter().write(mapper.writeValueAsString(errorResponse));
            }
        };
    }

    /**
     * Custom access denied handler for handling 403 Forbidden responses
     */
    @Bean
    public AccessDeniedHandler customAccessDeniedHandler() {
        return new AccessDeniedHandler() {
            @Override
            public void handle(HttpServletRequest request, 
                             HttpServletResponse response,
                             AccessDeniedException accessDeniedException) throws IOException {
                
                log.warn("Access denied for request: {} - {}", 
                        request.getRequestURI(), accessDeniedException.getMessage());
                
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                
                Map<String, Object> errorResponse = new HashMap<>();
                errorResponse.put("timestamp", LocalDateTime.now().toString());
                errorResponse.put("status", 403);
                errorResponse.put("error", "Forbidden");
                errorResponse.put("message", "Access denied");
                errorResponse.put("path", request.getRequestURI());
                
                // Determine required role based on the endpoint
                String requiredRole = determineRequiredRole(request.getRequestURI());
                if (requiredRole != null) {
                    errorResponse.put("details", "Access denied. Required role: " + requiredRole);
                } else {
                    errorResponse.put("details", "You do not have permission to access this resource");
                }
                
                ObjectMapper mapper = new ObjectMapper();
                response.getWriter().write(mapper.writeValueAsString(errorResponse));
            }
        };
    }

    /**
     * Determine the required role based on the request URI
     */
    private String determineRequiredRole(String uri) {
        if (uri.startsWith("/api/admin/")) {
            return "ADMIN";
        } else if (uri.startsWith("/api/gps/")) {
            return "DEVICE or ADMIN";
        } else if (uri.startsWith("/api/users/") || uri.startsWith("/api/toll/") || uri.startsWith("/api/payment/")) {
            return "USER or ADMIN";
        }
        return null;
    }
}
