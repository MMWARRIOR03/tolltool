package com.example.tollTool.integration;

import com.example.tollTool.service.RateLimitingService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class RateLimitingRedisIntegrationTest {
    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);
    static LettuceConnectionFactory connection;
    static RateLimitingService limiter;

    @BeforeAll
    static void setUp() {
        connection = new LettuceConnectionFactory(new RedisStandaloneConfiguration(redis.getHost(), redis.getMappedPort(6379)));
        connection.afterPropertiesSet();
        var template = new StringRedisTemplate(connection);
        template.afterPropertiesSet();
        limiter = new RateLimitingService(template);
    }

    @AfterAll
    static void close() {
        if (connection != null) connection.destroy();
    }

    @Test
    void concurrentRequestsCannotExceedAuthenticationLimit() throws Exception {
        int requests = 40;
        var ready = new CountDownLatch(requests);
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(requests);
        try {
            var results = new ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < requests; i++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out waiting for start");
                    return limiter.isAuthRequestAllowed("integration-client");
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            int allowed = 0;
            for (var result : results) if (result.get(10, TimeUnit.SECONDS)) allowed++;
            assertEquals(10, allowed);
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }
}
