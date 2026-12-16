package com.example.tollTool.config;

import com.example.tollTool.service.RateLimitingService;
import com.example.tollTool.service.SecurityAuditService;
import com.example.tollTool.service.TollUserPrincipal;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RateLimitingFilterTest {
    private RateLimitingService rateLimits;
    private RateLimitingFilter filter;

    @BeforeEach
    void setUp() {
        rateLimits = mock(RateLimitingService.class);
        filter = new RateLimitingFilter(rateLimits, mock(SecurityAuditService.class), new ObjectMapper());
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsAuthenticationRequestsOverLimitUsingConnectionAddress() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRemoteAddr("192.0.2.10");
        request.addHeader("X-Forwarded-For", "192.0.2.20");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        assertEquals(429, response.getStatus());
        assertNull(chain.getRequest());
        verify(rateLimits).isAuthRequestAllowed("192.0.2.10");
    }

    @Test
    void usesAuthenticatedDeviceIdentityInsteadOfRequestHeader() throws Exception {
        var principal = TollUserPrincipal.createForDevice("device-1", "vehicle-1");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(rateLimits.isGpsRequestAllowed("device-1")).thenReturn(true);
        var request = new MockHttpServletRequest("POST", "/api/gps/location");
        request.addHeader("X-Vehicle-ID", "forged-id");
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());
        verify(rateLimits).isGpsRequestAllowed("device-1");
    }

    @Test
    void rateLimitsPaymentUsingAuthenticatedUser() throws Exception {
        var principal = TollUserPrincipal.builder().userId("user-1").userType("USER")
                .authorities(java.util.List.of("ROLE_USER")).build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(rateLimits.isPaymentRequestAllowed("user-1")).thenReturn(true);
        var request = new MockHttpServletRequest("POST", "/api/payments/process/123");
        request.addHeader("X-User-ID", "forged-id");
        var chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());
        verify(rateLimits).isPaymentRequestAllowed("user-1");
    }
}
