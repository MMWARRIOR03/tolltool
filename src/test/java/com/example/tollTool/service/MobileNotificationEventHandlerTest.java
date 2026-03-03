package com.example.tollTool.service;

import com.example.tollTool.dto.event.TripCompletedEvent;
import com.example.tollTool.dto.event.LowBalanceEvent;
import com.example.tollTool.dto.event.PaymentProcessedEvent;
import com.example.tollTool.entity.User;
import com.example.tollTool.entity.UserStatus;
import com.example.tollTool.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MobileNotificationEventHandlerTest {

    @Mock
    private NotificationService notificationService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private MobileNotificationEventHandler eventHandler;

    private User testUser;
    private TripCompletedEvent tripCompletedEvent;
    private LowBalanceEvent lowBalanceEvent;
    private PaymentProcessedEvent paymentProcessedEvent;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .userId("test-user-123")
                .email("test@example.com")
                .phoneNumber("+919876543210")
                .firstName("Test")
                .lastName("User")
                .accountBalance(BigDecimal.valueOf(50.0))
                .status(UserStatus.ACTIVE)
                .emailVerified(true)
                .phoneVerified(true)
                .build();

        tripCompletedEvent = TripCompletedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .timestamp(LocalDateTime.now())
                .vehicleId("vehicle-123")
                .userId("test-user-123")
                .transactionId("txn-123")
                .tollAmount(BigDecimal.valueOf(25.50))
                .distanceKm(BigDecimal.valueOf(12.75))
                .tollZoneName("Mumbai-Pune Highway")
                .entryPoint("Mumbai Toll Plaza")
                .exitPoint("Pune Toll Plaza")
                .build();

        lowBalanceEvent = LowBalanceEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .timestamp(LocalDateTime.now())
                .userId("test-user-123")
                .currentBalance(BigDecimal.valueOf(50.0))
                .threshold(BigDecimal.valueOf(100.0))
                .userEmail("test@example.com")
                .userPhone("+919876543210")
                .phoneVerified(true)
                .build();

        paymentProcessedEvent = PaymentProcessedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .timestamp(LocalDateTime.now())
                .vehicleId("vehicle-123")
                .transactionId("txn-123")
                .amount(BigDecimal.valueOf(25.50))
                .paymentStatus("SUCCESS")
                .build();
    }

    @Test
    void handleTripCompleted_ShouldSendNotification_WhenUserExists() {
        // Given
        when(userRepository.findById("test-user-123")).thenReturn(Optional.of(testUser));

        // When
        eventHandler.handleTripCompleted(tripCompletedEvent);

        // Then
        verify(userRepository).findById("test-user-123");
        verify(notificationService).sendTripCompletionNotification(
                eq(testUser),
                eq("vehicle-123"),
                eq(BigDecimal.valueOf(25.50)),
                eq(BigDecimal.valueOf(12.75)),
                eq("Mumbai-Pune Highway")
        );
    }

    @Test
    void handleTripCompleted_ShouldLogWarning_WhenUserNotFound() {
        // Given
        when(userRepository.findById("test-user-123")).thenReturn(Optional.empty());

        // When
        eventHandler.handleTripCompleted(tripCompletedEvent);

        // Then
        verify(userRepository).findById("test-user-123");
        verify(notificationService, never()).sendTripCompletionNotification(any(), any(), any(), any(), any());
    }

    @Test
    void handleLowBalance_ShouldSendNotification_WhenUserExists() {
        // Given
        when(userRepository.findById("test-user-123")).thenReturn(Optional.of(testUser));

        // When
        eventHandler.handleLowBalance(lowBalanceEvent);

        // Then
        verify(userRepository).findById("test-user-123");
        verify(notificationService).sendLowBalanceNotification(testUser);
    }

    @Test
    void handleLowBalance_ShouldLogWarning_WhenUserNotFound() {
        // Given
        when(userRepository.findById("test-user-123")).thenReturn(Optional.empty());

        // When
        eventHandler.handleLowBalance(lowBalanceEvent);

        // Then
        verify(userRepository).findById("test-user-123");
        verify(notificationService, never()).sendLowBalanceNotification(any());
    }

    @Test
    void handlePaymentProcessed_ShouldSendSuccessNotification_WhenPaymentSuccessful() {
        // When
        eventHandler.handlePaymentProcessed(paymentProcessedEvent);

        // Then
        verify(notificationService).sendPaymentSuccessNotification(
                eq("vehicle-123"),
                any(UUID.class),
                eq(BigDecimal.valueOf(25.50))
        );
        verify(notificationService, never()).sendPaymentFailureNotification(any(), any(), any(), any());
    }

    @Test
    void handlePaymentProcessed_ShouldSendFailureNotification_WhenPaymentFailed() {
        // Given
        paymentProcessedEvent.setPaymentStatus("FAILED");

        // When
        eventHandler.handlePaymentProcessed(paymentProcessedEvent);

        // Then
        verify(notificationService).sendPaymentFailureNotification(
                eq("vehicle-123"),
                any(UUID.class),
                eq(BigDecimal.valueOf(25.50)),
                eq("Payment processing failed")
        );
        verify(notificationService, never()).sendPaymentSuccessNotification(any(), any(), any());
    }

    @Test
    void handlePaymentProcessed_ShouldHandleException_WhenNotificationFails() {
        // Given
        doThrow(new RuntimeException("Notification service error"))
                .when(notificationService).sendPaymentSuccessNotification(any(), any(), any());

        // When & Then - should not throw exception
        eventHandler.handlePaymentProcessed(paymentProcessedEvent);

        // Verify the method was called despite the exception
        verify(notificationService).sendPaymentSuccessNotification(any(), any(), any());
    }
}