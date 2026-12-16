package com.example.tollTool.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RateLimitingServiceTest {
    @Mock RedisTemplate<String, String> redis;
    @Mock ZSetOperations<String, String> sortedSets;
    RateLimitingService limiter;

    @BeforeEach
    void setUp() {
        limiter = new RateLimitingService(redis);
    }

    @Test
    void gpsRequestUsesDeviceKeyAndLimit() {
        when(redis.execute(any(RedisScript.class), eq(List.of("rate_limit:gps:device-1")),
                anyString(), anyString(), eq("60"), anyString(), anyString())).thenReturn(1L);
        assertTrue(limiter.isGpsRequestAllowed("device-1"));
    }

    @Test
    void authenticationRequestIsRejectedWhenScriptReturnsZero() {
        when(redis.execute(any(RedisScript.class), eq(List.of("rate_limit:auth:192.0.2.1")),
                anyString(), anyString(), eq("10"), anyString(), anyString())).thenReturn(0L);
        assertFalse(limiter.isAuthRequestAllowed("192.0.2.1"));
    }

    @Test
    void apiAndPaymentUseTheirOwnLimits() {
        when(redis.execute(any(RedisScript.class), eq(List.of("rate_limit:api:192.0.2.1")),
                anyString(), anyString(), eq("100"), anyString(), anyString())).thenReturn(1L);
        when(redis.execute(any(RedisScript.class), eq(List.of("rate_limit:payment:user-1")),
                anyString(), anyString(), eq("20"), anyString(), anyString())).thenReturn(0L);
        assertTrue(limiter.isApiRequestAllowed("192.0.2.1"));
        assertFalse(limiter.isPaymentRequestAllowed("user-1"));
    }

    @Test
    void redisFailureBlocksAuthentication() {
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("Redis unavailable"));
        assertFalse(limiter.isAuthRequestAllowed("192.0.2.1"));
    }

    @Test
    void redisFailureRetainsGpsAvailabilityPolicy() {
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("Redis unavailable"));
        assertTrue(limiter.isGpsRequestAllowed("device-1"));
    }

    @Test
    void countsRemainingAndResetsKeys() {
        when(redis.opsForZSet()).thenReturn(sortedSets);
        when(sortedSets.count(eq("key"), anyDouble(), anyDouble())).thenReturn(30L);
        assertEquals(70, limiter.getRemainingRequests("key", 100, Duration.ofMinutes(1)));
        limiter.resetRateLimit("key");
        verify(redis).delete("key");
    }
}
