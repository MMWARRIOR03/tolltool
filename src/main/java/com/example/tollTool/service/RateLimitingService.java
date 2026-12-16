package com.example.tollTool.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Service for API rate limiting using Redis-based sliding window algorithm.
 * Implements different rate limits for different types of requests.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RateLimitingService {

    private final RedisTemplate<String, String> redisTemplate;

    // Rate limit configurations
    @Value("${toll.security.rate-limit.gps-requests-per-minute:60}")
    private int gpsRequestsPerMinute = 60;
    @Value("${toll.security.rate-limit.api-requests-per-minute:100}")
    private int apiRequestsPerMinute = 100;
    @Value("${toll.security.rate-limit.auth-requests-per-minute:10}")
    private int authRequestsPerMinute = 10;
    @Value("${toll.security.rate-limit.payment-requests-per-minute:20}")
    private int paymentRequestsPerMinute = 20;

    private static final DefaultRedisScript<Long> ALLOW_REQUEST = new DefaultRedisScript<>("""
        redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
        if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[3]) then return 0 end
        redis.call('ZADD', KEYS[1], ARGV[2], ARGV[4])
        redis.call('PEXPIRE', KEYS[1], ARGV[5])
        return 1
        """, Long.class);

    /**
     * Checks if a GPS request is allowed for the given vehicle ID.
     * 
     * @param vehicleId The vehicle identifier
     * @return true if request is allowed, false if rate limit exceeded
     */
    public boolean isGpsRequestAllowed(String vehicleId) {
        String key = "rate_limit:gps:" + vehicleId;
        return isRequestAllowed(key, gpsRequestsPerMinute, Duration.ofMinutes(1), true);
    }

    /**
     * Checks if an API request is allowed for the given client IP.
     * 
     * @param clientIp The client IP address
     * @return true if request is allowed, false if rate limit exceeded
     */
    public boolean isApiRequestAllowed(String clientIp) {
        String key = "rate_limit:api:" + clientIp;
        return isRequestAllowed(key, apiRequestsPerMinute, Duration.ofMinutes(1), true);
    }

    /**
     * Checks if an authentication request is allowed for the given client IP.
     * 
     * @param clientIp The client IP address
     * @return true if request is allowed, false if rate limit exceeded
     */
    public boolean isAuthRequestAllowed(String clientIp) {
        String key = "rate_limit:auth:" + clientIp;
        return isRequestAllowed(key, authRequestsPerMinute, Duration.ofMinutes(1), false);
    }

    /**
     * Checks if a payment request is allowed for the given user ID.
     * 
     * @param userId The user identifier
     * @return true if request is allowed, false if rate limit exceeded
     */
    public boolean isPaymentRequestAllowed(String userId) {
        String key = "rate_limit:payment:" + userId;
        return isRequestAllowed(key, paymentRequestsPerMinute, Duration.ofMinutes(1), true);
    }

    /**
     * Generic rate limiting implementation using sliding window counter.
     * 
     * @param key Redis key for the rate limit counter
     * @param maxRequests Maximum number of requests allowed
     * @param window Time window for the rate limit
     * @return true if request is allowed, false if rate limit exceeded
     */
    private boolean isRequestAllowed(String key, int maxRequests, Duration window, boolean failOpen) {
        try {
            long currentTime = System.currentTimeMillis();
            Long allowed = redisTemplate.execute(ALLOW_REQUEST, List.of(key),
                    Long.toString(currentTime - window.toMillis()), Long.toString(currentTime),
                    Integer.toString(maxRequests), UUID.randomUUID().toString(),
                    Long.toString(window.plusMinutes(1).toMillis()));
            return Long.valueOf(1).equals(allowed);

        } catch (Exception e) {
            log.error("Error checking rate limit for key: {}", key, e);
            // Authentication fails closed; other endpoints retain the availability-first policy.
            return failOpen;
        }
    }

    /**
     * Gets the current request count for a specific key.
     * 
     * @param key Redis key for the rate limit counter
     * @param window Time window to check
     * @return Current request count in the window
     */
    public long getCurrentRequestCount(String key, Duration window) {
        try {
            long currentTime = System.currentTimeMillis();
            long windowStart = currentTime - window.toMillis();
            
            Long count = redisTemplate.opsForZSet().count(key, windowStart, currentTime);
            return count != null ? count : 0;
        } catch (Exception e) {
            log.error("Error getting request count for key: {}", key, e);
            return 0;
        }
    }

    /**
     * Resets the rate limit for a specific key (admin function).
     * 
     * @param key Redis key to reset
     */
    public void resetRateLimit(String key) {
        try {
            redisTemplate.delete(key);
            log.info("Rate limit reset for key: {}", key);
        } catch (Exception e) {
            log.error("Error resetting rate limit for key: {}", key, e);
        }
    }

    /**
     * Gets remaining requests for a specific key.
     * 
     * @param key Redis key for the rate limit counter
     * @param maxRequests Maximum requests allowed
     * @param window Time window
     * @return Number of remaining requests
     */
    public long getRemainingRequests(String key, int maxRequests, Duration window) {
        long currentCount = getCurrentRequestCount(key, window);
        return Math.max(0, maxRequests - currentCount);
    }
}
