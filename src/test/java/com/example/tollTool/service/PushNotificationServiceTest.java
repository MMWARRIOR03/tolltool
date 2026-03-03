package com.example.tollTool.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class PushNotificationServiceTest {

    @InjectMocks
    private PushNotificationService pushNotificationService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(pushNotificationService, "pushNotificationsEnabled", true);
        ReflectionTestUtils.setField(pushNotificationService, "fcmServerKey", "test-server-key");
        ReflectionTestUtils.setField(pushNotificationService, "fcmUrl", "https://fcm.googleapis.com/fcm/send");
    }

    @Test
    void sendPushNotification_ShouldReturnTrue_WhenNotificationsEnabled() {
        // Given
        String userId = "test-user-123";
        String title = "Test Notification";
        String message = "This is a test message";
        String data = "{\"type\":\"test\"}";

        // When
        CompletableFuture<Boolean> result = pushNotificationService.sendPushNotification(userId, title, message, data);

        // Then
        assertNotNull(result);
        assertTrue(result.join());
    }

    @Test
    void sendPushNotification_ShouldReturnFalse_WhenNotificationsDisabled() {
        // Given
        ReflectionTestUtils.setField(pushNotificationService, "pushNotificationsEnabled", false);
        String userId = "test-user-123";
        String title = "Test Notification";
        String message = "This is a test message";
        String data = "{\"type\":\"test\"}";

        // When
        CompletableFuture<Boolean> result = pushNotificationService.sendPushNotification(userId, title, message, data);

        // Then
        assertNotNull(result);
        assertFalse(result.join());
    }

    @Test
    void sendBulkPushNotification_ShouldReturnCorrectCount_WhenNotificationsEnabled() {
        // Given
        String[] userIds = {"user1", "user2", "user3"};
        String title = "Bulk Notification";
        String message = "This is a bulk message";
        String data = "{\"type\":\"bulk\"}";

        // When
        CompletableFuture<Integer> result = pushNotificationService.sendBulkPushNotification(userIds, title, message, data);

        // Then
        assertNotNull(result);
        assertEquals(3, result.join());
    }

    @Test
    void sendBulkPushNotification_ShouldReturnZero_WhenNotificationsDisabled() {
        // Given
        ReflectionTestUtils.setField(pushNotificationService, "pushNotificationsEnabled", false);
        String[] userIds = {"user1", "user2", "user3"};
        String title = "Bulk Notification";
        String message = "This is a bulk message";
        String data = "{\"type\":\"bulk\"}";

        // When
        CompletableFuture<Integer> result = pushNotificationService.sendBulkPushNotification(userIds, title, message, data);

        // Then
        assertNotNull(result);
        assertEquals(0, result.join());
    }

    @Test
    void sendTopicPushNotification_ShouldReturnTrue_WhenNotificationsEnabled() {
        // Given
        String topic = "test-topic";
        String title = "Topic Notification";
        String message = "This is a topic message";
        String data = "{\"type\":\"topic\"}";

        // When
        CompletableFuture<Boolean> result = pushNotificationService.sendTopicPushNotification(topic, title, message, data);

        // Then
        assertNotNull(result);
        assertTrue(result.join());
    }

    @Test
    void sendTopicPushNotification_ShouldReturnFalse_WhenNotificationsDisabled() {
        // Given
        ReflectionTestUtils.setField(pushNotificationService, "pushNotificationsEnabled", false);
        String topic = "test-topic";
        String title = "Topic Notification";
        String message = "This is a topic message";
        String data = "{\"type\":\"topic\"}";

        // When
        CompletableFuture<Boolean> result = pushNotificationService.sendTopicPushNotification(topic, title, message, data);

        // Then
        assertNotNull(result);
        assertFalse(result.join());
    }

    @Test
    void registerFCMToken_ShouldNotThrowException() {
        // Given
        String userId = "test-user-123";
        String fcmToken = "test-fcm-token-12345";

        // When & Then - should not throw exception
        assertDoesNotThrow(() -> pushNotificationService.registerFCMToken(userId, fcmToken));
    }

    @Test
    void unregisterFCMToken_ShouldNotThrowException() {
        // Given
        String userId = "test-user-123";

        // When & Then - should not throw exception
        assertDoesNotThrow(() -> pushNotificationService.unregisterFCMToken(userId));
    }
}