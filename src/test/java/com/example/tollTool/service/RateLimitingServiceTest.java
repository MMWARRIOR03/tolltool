package com.example.tollTool.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for RateLimitingService.
 * Tests rate limiting functionality using Redis.
 */
@ExtendWith(MockitoExtension.class)
class RateLimitingServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ZSetOperations<String, String> zSetOperations;

    private RateLimitingService rateLimitingService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        rateLimitingService = new RateLimitingService(redisTemplate);
    }

    @Test
    void testGpsRequestAllowed_WithinLimit() {
        // Given
        String vehicleId = "TEST_VEHICLE_001";
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(5L);

        // When
        boolean result = rateLimitingService.isGpsRequestAllowed(vehicleId);

        // Then
        assertTrue(result);
        verify(zSetOperations).removeRangeByScore(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).add(anyString(), anyString(), anyDouble());
        verify(redisTemplate).expire(anyString(), any(Duration.class));
    }

    @Test
    void testGpsRequestBlocked_ExceedsLimit() {
        // Given
        String vehicleId = "TEST_VEHICLE_001";
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(60L);

        // When
        boolean result = rateLimitingService.isGpsRequestAllowed(vehicleId);

        // Then
        assertFalse(result);
        verify(zSetOperations).removeRangeByScore(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations, never()).add(anyString(), anyString(), anyDouble());
    }

    @Test
    void testApiRequestAllowed_WithinLimit() {
        // Given
        String clientIp = "192.168.1.100";
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(50L);

        // When
        boolean result = rateLimitingService.isApiRequestAllowed(clientIp);

        // Then
        assertTrue(result);
        verify(zSetOperations).removeRangeByScore(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).add(anyString(), anyString(), anyDouble());
    }

    @Test
    void testApiRequestBlocked_ExceedsLimit() {
        // Given
        String clientIp = "192.168.1.100";
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(100L);

        // When
        boolean result = rateLimitingService.isApiRequestAllowed(clientIp);

        // Then
        assertFalse(result);
        verify(zSetOperations).removeRangeByScore(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations, never()).add(anyString(), anyString(), anyDouble());
    }

    @Test
    void testAuthRequestAllowed_WithinLimit() {
        // Given
        String clientIp = "192.168.1.100";
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(5L);

        // When
        boolean result = rateLimitingService.isAuthRequestAllowed(clientIp);

        // Then
        assertTrue(result);
        verify(zSetOperations).removeRangeByScore(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).add(anyString(), anyString(), anyDouble());
    }

    @Test
    void testAuthRequestBlocked_ExceedsLimit() {
        // Given
        String clientIp = "192.168.1.100";
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(10L);

        // When
        boolean result = rateLimitingService.isAuthRequestAllowed(clientIp);

        // Then
        assertFalse(result);
        verify(zSetOperations).removeRangeByScore(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations, never()).add(anyString(), anyString(), anyDouble());
    }

    @Test
    void testPaymentRequestAllowed_WithinLimit() {
        // Given
        String userId = "USER_001";
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(10L);

        // When
        boolean result = rateLimitingService.isPaymentRequestAllowed(userId);

        // Then
        assertTrue(result);
        verify(zSetOperations).removeRangeByScore(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).add(anyString(), anyString(), anyDouble());
    }

    @Test
    void testPaymentRequestBlocked_ExceedsLimit() {
        // Given
        String userId = "USER_001";
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(20L);

        // When
        boolean result = rateLimitingService.isPaymentRequestAllowed(userId);

        // Then
        assertFalse(result);
        verify(zSetOperations).removeRangeByScore(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
        verify(zSetOperations, never()).add(anyString(), anyString(), anyDouble());
    }

    @Test
    void testGetCurrentRequestCount() {
        // Given
        String key = "test_key";
        Duration window = Duration.ofMinutes(1);
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(15L);

        // When
        long count = rateLimitingService.getCurrentRequestCount(key, window);

        // Then
        assertEquals(15L, count);
        verify(zSetOperations).count(anyString(), anyDouble(), anyDouble());
    }

    @Test
    void testGetCurrentRequestCount_RedisException() {
        // Given
        String key = "test_key";
        Duration window = Duration.ofMinutes(1);
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble()))
                .thenThrow(new RuntimeException("Redis connection error"));

        // When
        long count = rateLimitingService.getCurrentRequestCount(key, window);

        // Then
        assertEquals(0L, count);
    }

    @Test
    void testResetRateLimit() {
        // Given
        String key = "test_key";

        // When
        rateLimitingService.resetRateLimit(key);

        // Then
        verify(redisTemplate).delete(key);
    }

    @Test
    void testGetRemainingRequests() {
        // Given
        String key = "test_key";
        int maxRequests = 100;
        Duration window = Duration.ofMinutes(1);
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(30L);

        // When
        long remaining = rateLimitingService.getRemainingRequests(key, maxRequests, window);

        // Then
        assertEquals(70L, remaining);
    }

    @Test
    void testGetRemainingRequests_ExceedsLimit() {
        // Given
        String key = "test_key";
        int maxRequests = 100;
        Duration window = Duration.ofMinutes(1);
        when(zSetOperations.count(anyString(), anyDouble(), anyDouble())).thenReturn(120L);

        // When
        long remaining = rateLimitingService.getRemainingRequests(key, maxRequests, window);

        // Then
        assertEquals(0L, remaining);
    }

    @Test
    void testRateLimitingFailsOpen_OnRedisException() {
        // Given
        String vehicleId = "TEST_VEHICLE_001";
        when(zSetOperations.removeRangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenThrow(new RuntimeException("Redis connection error"));

        // When
        boolean result = rateLimitingService.isGpsRequestAllowed(vehicleId);

        // Then
        assertTrue(result); // Should fail open (allow request) when Redis is down
    }
}
