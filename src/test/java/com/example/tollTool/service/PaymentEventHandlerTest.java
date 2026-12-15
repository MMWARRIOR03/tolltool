package com.example.tollTool.service;

import com.example.tollTool.config.RabbitMQConfig;
import com.example.tollTool.dto.event.PaymentProcessedEvent;
import com.example.tollTool.dto.event.TollCalculatedEvent;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.repository.TollTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for PaymentEventHandler service.
 * Tests RabbitMQ event handling for payment processing.
 */
@ExtendWith(MockitoExtension.class)
class PaymentEventHandlerTest {

    @Mock
    private PaymentService paymentService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private TollTransactionRepository tollTransactionRepository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private PaymentEventHandler paymentEventHandler;

    private TollTransaction testTransaction;
    private UUID testTransactionId;

    @BeforeEach
    void setUp() {
        testTransactionId = UUID.randomUUID();
        testTransaction = TollTransaction.builder()
            .transactionId(testTransactionId)
            .vehicleId("TEST_VEHICLE_001")
            .totalAmount(BigDecimal.valueOf(150.00))
            .paymentStatus(PaymentStatus.PENDING)
            .transactionTime(LocalDateTime.now())
            .build();
    }

    @Test
    void testHandleTollCalculatedEvent_Success() {
        // Arrange
        TollCalculatedEvent event = TollCalculatedEvent.builder()
            .eventId(UUID.randomUUID().toString())
            .vehicleId("TEST_VEHICLE_001")
            .timestamp(LocalDateTime.now())
            .transactionId(testTransactionId.toString())
            .amount(BigDecimal.valueOf(150.00))
            .routeSegmentId(UUID.randomUUID().toString())
            .build();

        when(tollTransactionRepository.findById(testTransactionId))
            .thenReturn(Optional.of(testTransaction));
        
        PaymentResult successResult = PaymentResult.success(testTransactionId, "PAY_REF_123");
        when(paymentService.processPayment(testTransaction))
            .thenReturn(CompletableFuture.completedFuture(successResult));

        when(notificationService.sendPaymentNotification(anyString(), anyString(), anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));

        // Act
        paymentEventHandler.handleTollCalculatedEvent(event);

        // Assert
        verify(tollTransactionRepository).findById(testTransactionId);
        verify(paymentService).processPayment(testTransaction);
        
        // Wait a bit for async processing
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void testHandleTollCalculatedEvent_TransactionNotFound() {
        // Arrange
        TollCalculatedEvent event = TollCalculatedEvent.builder()
            .eventId(UUID.randomUUID().toString())
            .vehicleId("TEST_VEHICLE_001")
            .timestamp(LocalDateTime.now())
            .transactionId(testTransactionId.toString())
            .amount(BigDecimal.valueOf(150.00))
            .build();

        when(tollTransactionRepository.findById(testTransactionId))
            .thenReturn(Optional.empty());

        // Act
        paymentEventHandler.handleTollCalculatedEvent(event);

        // Assert
        verify(tollTransactionRepository, atLeastOnce()).findById(testTransactionId);
        verify(paymentService, never()).processPayment(any());
    }

    @Test
    void testHandleTollCalculatedEvent_TransactionNotPending() {
        // Arrange
        testTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        
        TollCalculatedEvent event = TollCalculatedEvent.builder()
            .eventId(UUID.randomUUID().toString())
            .vehicleId("TEST_VEHICLE_001")
            .timestamp(LocalDateTime.now())
            .transactionId(testTransactionId.toString())
            .amount(BigDecimal.valueOf(150.00))
            .build();

        when(tollTransactionRepository.findById(testTransactionId))
            .thenReturn(Optional.of(testTransaction));

        // Act
        paymentEventHandler.handleTollCalculatedEvent(event);

        // Assert
        verify(tollTransactionRepository).findById(testTransactionId);
        verify(paymentService, never()).processPayment(any());
    }

    @Test
    void testHandlePaymentProcessedEvent_Completed() {
        // Arrange
        PaymentProcessedEvent event = PaymentProcessedEvent.builder()
            .eventId(UUID.randomUUID().toString())
            .vehicleId("TEST_VEHICLE_001")
            .timestamp(LocalDateTime.now())
            .transactionId(testTransactionId.toString())
            .amount(BigDecimal.valueOf(150.00))
            .paymentStatus(PaymentStatus.COMPLETED.name())
            .build();

        testTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        testTransaction.setPaymentReference("PAY_REF_123");

        when(tollTransactionRepository.findById(testTransactionId))
            .thenReturn(Optional.of(testTransaction));

        when(notificationService.sendPaymentNotification(anyString(), anyString(), anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));

        // Act
        paymentEventHandler.handlePaymentProcessedEvent(event);

        // Assert
        verify(tollTransactionRepository).findById(testTransactionId);
        verify(notificationService).sendPaymentNotification(
            eq("TEST_VEHICLE_001"), 
            eq(testTransactionId.toString()), 
            contains("Payment successful")
        );
        verify(rabbitTemplate).convertAndSend(
            eq(RabbitMQConfig.NOTIFICATION_EXCHANGE),
            eq(RabbitMQConfig.NOTIFICATION_ROUTING_KEY),
            any(Object.class)
        );
    }

    @Test
    void testHandlePaymentProcessedEvent_Failed() {
        // Arrange
        PaymentProcessedEvent event = PaymentProcessedEvent.builder()
            .eventId(UUID.randomUUID().toString())
            .vehicleId("TEST_VEHICLE_001")
            .timestamp(LocalDateTime.now())
            .transactionId(testTransactionId.toString())
            .amount(BigDecimal.valueOf(150.00))
            .paymentStatus(PaymentStatus.FAILED.name())
            .build();

        testTransaction.setPaymentStatus(PaymentStatus.FAILED);

        when(tollTransactionRepository.findById(testTransactionId))
            .thenReturn(Optional.of(testTransaction));

        when(notificationService.sendPaymentNotification(anyString(), anyString(), anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));

        // Act
        paymentEventHandler.handlePaymentProcessedEvent(event);

        // Assert
        verify(tollTransactionRepository).findById(testTransactionId);
        verify(notificationService).sendPaymentNotification(
            eq("TEST_VEHICLE_001"), 
            eq(testTransactionId.toString()), 
            contains("Payment failed")
        );
        verify(rabbitTemplate).convertAndSend(
            eq(RabbitMQConfig.NOTIFICATION_EXCHANGE),
            eq(RabbitMQConfig.NOTIFICATION_ROUTING_KEY),
            any(Object.class)
        );
    }

    @Test
    void testHandlePaymentProcessedEvent_Refunded() {
        // Arrange
        PaymentProcessedEvent event = PaymentProcessedEvent.builder()
            .eventId(UUID.randomUUID().toString())
            .vehicleId("TEST_VEHICLE_001")
            .timestamp(LocalDateTime.now())
            .transactionId(testTransactionId.toString())
            .amount(BigDecimal.valueOf(150.00))
            .paymentStatus(PaymentStatus.REFUNDED.name())
            .build();

        testTransaction.setPaymentStatus(PaymentStatus.REFUNDED);

        when(tollTransactionRepository.findById(testTransactionId))
            .thenReturn(Optional.of(testTransaction));

        when(notificationService.sendPaymentNotification(anyString(), anyString(), anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));

        // Act
        paymentEventHandler.handlePaymentProcessedEvent(event);

        // Assert
        verify(tollTransactionRepository).findById(testTransactionId);
        verify(notificationService).sendPaymentNotification(
            eq("TEST_VEHICLE_001"), 
            eq(testTransactionId.toString()), 
            contains("Refund processed")
        );
        verify(rabbitTemplate).convertAndSend(
            eq(RabbitMQConfig.NOTIFICATION_EXCHANGE),
            eq(RabbitMQConfig.NOTIFICATION_ROUTING_KEY),
            any(Object.class)
        );
    }

    @Test
    void testHandlePaymentProcessedEvent_TransactionNotFound() {
        // Arrange
        PaymentProcessedEvent event = PaymentProcessedEvent.builder()
            .eventId(UUID.randomUUID().toString())
            .vehicleId("TEST_VEHICLE_001")
            .timestamp(LocalDateTime.now())
            .transactionId(testTransactionId.toString())
            .amount(BigDecimal.valueOf(150.00))
            .paymentStatus(PaymentStatus.COMPLETED.name())
            .build();

        when(tollTransactionRepository.findById(testTransactionId))
            .thenReturn(Optional.empty());

        // Act
        paymentEventHandler.handlePaymentProcessedEvent(event);

        // Assert
        verify(tollTransactionRepository).findById(testTransactionId);
        verify(notificationService, never()).sendPaymentNotification(anyString(), anyString(), anyString());
        verify(rabbitTemplate, never()).convertAndSend(anyString(), anyString(), any(Object.class));
    }
}
