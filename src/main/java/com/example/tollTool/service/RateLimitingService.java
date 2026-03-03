package com.example.tollTool.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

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
    private static final int GPS_REQUESTS_PER_MINUTE = 60; // GPS updates
    private static final int API_REQUESTS_PER_MINUTE = 100; // General API requests
    private static final int AUTH_REQUESTS_PER_MINUTE = 10; // Authentication requests
    private static final int PAYMENT_REQUESTS_PER_MINUTE = 20; // Payment requests

    /**
     * Checks if a GPS request is allowed for the given vehicle ID.
     * 
     * @param vehicleId The vehicle identifier
     * @return true if request is allowed, false if rate limit exceeded
     */
    public boolean isGpsRequestAllowed(String vehicleId) {
        String key = "rate_limit:gps:" + vehicleId;
        return isRequestAllowed(key, GPS_REQUESTS_PER_MINUTE, Duration.ofMinutes(1));
    }

    /**
     * Checks if an API request is allowed for the given client IP.
     * 
     * @param clientIp The client IP address
     * @return true if request is allowed, false if rate limit exceeded
     */
    public boolean isApiRequestAllowed(String clientIp) {
        String key = "rate_limit:api:" + clientIp;
        return isRequestAllowed(key, API_REQUESTS_PER_MINUTE, Duration.ofMinutes(1));
    }

    /**
     * Checks if an authentication request is allowed for the given client IP.
     * 
     * @param clientIp The client IP address
     * @return true if request is allowed, false if rate limit exceeded
     */
    public boolean isAuthRequestAllowed(String clientIp) {
        String key = "rate_limit:auth:" + clientIp;
        return isRequestAllowed(key, AUTH_REQUESTS_PER_MINUTE, Duration.ofMinutes(1));
    }

    /**
     * Checks if a payment request is allowed for the given user ID.
     * 
     * @param userId The user identifier
     * @return true if request is allowed, false if rate limit exceeded
     */
    public boolean isPaymentRequestAllowed(String userId) {
        String key = "rate_limit:payment:" + userId;
        return isRequestAllowed(key, PAYMENT_REQUESTS_PER_MINUTE, Duration.ofMinutes(1));
    }

    /**
     * Generic rate limiting implementation using sliding window counter.
     * 
     * @param key Redis key for the rate limit counter
     * @param maxRequests Maximum number of requests allowed
     * @param window Time window for the rate limit
     * @return true if request is allowed, false if rate limit exceeded
     */
    private boolean isRequestAllowed(String key, int maxRequests, Duration window) {
        try {
            long currentTime = System.currentTimeMillis();
            long windowStart = currentTime - window.toMillis();

            // Remove expired entries
            redisTemplate.opsForZSet().removeRangeByScore(key, 0, windowStart);

            // Count current requests in the window
            Long currentCount = redisTemplate.opsForZSet().count(key, windowStart, currentTime);

            if (currentCount != null && currentCount >= maxRequests) {
                log.warn("Rate limit exceeded for key: {}, current count: {}, max: {}", 
                        key, currentCount, maxRequests);
                return false;
            }

            // Add current request
            redisTemplate.opsForZSet().add(key, String.valueOf(currentTime), currentTime);

            // Set expiration for cleanup
            redisTemplate.expire(key, window.plusMinutes(1));

            return true;

        } catch (Exception e) {
            log.error("Error checking rate limit for key: {}", key, e);
            // In case of Redis failure, allow the request (fail open)
            return true;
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