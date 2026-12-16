package com.example.tollTool.service;

import com.example.tollTool.entity.PaymentMethod;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.repository.TollTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for PaymentService
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private TollTransactionRepository tollTransactionRepository;

    @Mock
    private PaymentValidationService paymentValidationService;

    @Mock
    private PaymentRetryService paymentRetryService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private PaymentService paymentService;

    private TollTransaction testTransaction;

    @BeforeEach
    void setUp() {
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "simulationEnabled", true);
        testTransaction = TollTransaction.builder()
            .transactionId(UUID.randomUUID())
            .vehicleId("TEST_VEHICLE_001")
            .routeSegmentId(UUID.randomUUID())
            .tollZoneId(UUID.randomUUID())
            .baseAmount(BigDecimal.valueOf(50.00))
            .dynamicMultiplier(BigDecimal.valueOf(1.2))
            .totalAmount(BigDecimal.valueOf(60.00))
            .distanceKm(BigDecimal.valueOf(10.5))
            .paymentStatus(PaymentStatus.PENDING)
            .paymentMethod(PaymentMethod.UPI)
            .transactionTime(LocalDateTime.now())
            .retryCount(0)
            .build();
    }

    @Test
    void simulatedPaymentIsDisabledByDefault() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "simulationEnabled", false);
        PaymentResult result = paymentService.processPayment(testTransaction).get();
        assertFalse(result.isSuccess());
        assertEquals(PaymentStatus.PENDING, testTransaction.getPaymentStatus());
        verifyNoInteractions(tollTransactionRepository, paymentValidationService);
    }

    @Test
    void simulatedTopUpIsDisabledByDefault() {
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "simulationEnabled", false);
        var user = com.example.tollTool.entity.User.builder().userId("USER_TEST").build();
        var request = com.example.tollTool.dto.AccountBalanceTopUpRequest.builder()
                .amount(BigDecimal.TEN).paymentMethod(PaymentMethod.UPI).upiId("user@example").build();
        assertFalse(paymentService.processTopUpPayment(user, request, UUID.randomUUID(), "topup-test").isSuccess());
    }

    @Test
    void cardDetailsAreNotSerializedOrLoggedByTheRequest() throws Exception {
        var request = com.example.tollTool.dto.AccountBalanceTopUpRequest.builder()
                .cardNumber("4111111111111111").cvv("987").build();
        String output = request.toString() + new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(request);
        assertFalse(output.contains("4111111111111111"));
        assertFalse(output.contains("987"));
    }

    @Test
    void mockDeclineDoesNotCompletePayment() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "mockOutcome", "DECLINED");
        when(paymentValidationService.validatePayment(any())).thenReturn(PaymentValidationResult.success());
        PaymentResult result = paymentService.processPayment(testTransaction).get();
        assertFalse(result.isSuccess());
        assertNotEquals(PaymentStatus.COMPLETED, testTransaction.getPaymentStatus());
    }

    @Test
    void mockRefundUpdatesCompletedTransaction() throws Exception {
        testTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        when(tollTransactionRepository.findById(testTransaction.getTransactionId())).thenReturn(java.util.Optional.of(testTransaction));
        PaymentResult result = paymentService.processRefund(testTransaction.getTransactionId(), "test refund").get();
        assertTrue(result.isSuccess());
        assertEquals(PaymentStatus.REFUNDED, testTransaction.getPaymentStatus());
        verify(tollTransactionRepository).save(testTransaction);
    }

    @Test
    void refundIsDisabledWithoutMockMode() throws Exception {
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "simulationEnabled", false);
        assertFalse(paymentService.processRefund(testTransaction.getTransactionId(), "test refund").get().isSuccess());
        verifyNoInteractions(tollTransactionRepository);
    }

    @Test
    void testProcessPayment_Success() throws Exception {
        // Arrange
        when(paymentValidationService.validatePayment(any(TollTransaction.class)))
            .thenReturn(PaymentValidationResult.success());
        when(tollTransactionRepository.save(any(TollTransaction.class)))
            .thenReturn(testTransaction);

        // Act
        CompletableFuture<PaymentResult> result = paymentService.processPayment(testTransaction);

        // Assert
        assertNotNull(result);
        PaymentResult paymentResult = result.get();
        assertNotNull(paymentResult);
        assertEquals(testTransaction.getTransactionId(), paymentResult.getTransactionId());
        
        // Verify interactions
        verify(paymentValidationService).validatePayment(testTransaction);
        verify(tollTransactionRepository, atLeastOnce()).save(testTransaction);
    }

    @Test
    void testProcessPayment_ValidationFailure() throws Exception {
        // Arrange
        when(paymentValidationService.validatePayment(any(TollTransaction.class)))
            .thenReturn(PaymentValidationResult.failure("Invalid payment method"));

        // Act
        CompletableFuture<PaymentResult> result = paymentService.processPayment(testTransaction);

        // Assert
        assertNotNull(result);
        PaymentResult paymentResult = result.get();
        assertFalse(paymentResult.isSuccess());
        assertEquals("Invalid payment method", paymentResult.getErrorMessage());
        
        // Verify validation was called but no save occurred
        verify(paymentValidationService).validatePayment(testTransaction);
        verify(tollTransactionRepository, never()).save(any());
    }

    @Test
    void testCancelPayment_Success() {
        // Arrange
        testTransaction.setPaymentStatus(PaymentStatus.PENDING);
        when(tollTransactionRepository.findById(testTransaction.getTransactionId()))
            .thenReturn(java.util.Optional.of(testTransaction));
        when(tollTransactionRepository.save(any(TollTransaction.class)))
            .thenReturn(testTransaction);

        // Act
        PaymentResult result = paymentService.cancelPayment(testTransaction.getTransactionId(), "User requested cancellation");

        // Assert
        assertTrue(result.isSuccess());
        assertEquals(testTransaction.getTransactionId(), result.getTransactionId());
        verify(tollTransactionRepository).save(testTransaction);
    }

    @Test
    void testCancelPayment_AlreadyCompleted() {
        // Arrange
        testTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        when(tollTransactionRepository.findById(testTransaction.getTransactionId()))
            .thenReturn(java.util.Optional.of(testTransaction));

        // Act
        PaymentResult result = paymentService.cancelPayment(testTransaction.getTransactionId(), "User requested cancellation");

        // Assert
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("Cannot cancel payment in status"));
        verify(tollTransactionRepository, never()).save(any());
    }

    @Test
    void testGetPaymentStatus() {
        // Arrange
        when(tollTransactionRepository.findById(testTransaction.getTransactionId()))
            .thenReturn(java.util.Optional.of(testTransaction));

        // Act
        PaymentStatus status = paymentService.getPaymentStatus(testTransaction.getTransactionId());

        // Assert
        assertEquals(PaymentStatus.PENDING, status);
        verify(tollTransactionRepository).findById(testTransaction.getTransactionId());
    }

    @Test
    void testGetPaymentStatus_TransactionNotFound() {
        // Arrange
        UUID nonExistentId = UUID.randomUUID();
        when(tollTransactionRepository.findById(nonExistentId))
            .thenReturn(java.util.Optional.empty());

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            paymentService.getPaymentStatus(nonExistentId);
        });
    }

    @Test
    void testValidatePaymentMethod() {
        // Arrange
        when(paymentValidationService.isPaymentMethodValid(PaymentMethod.UPI, BigDecimal.valueOf(100.00)))
            .thenReturn(true);

        // Act
        boolean isValid = paymentService.validatePaymentMethod(PaymentMethod.UPI, BigDecimal.valueOf(100.00));

        // Assert
        assertTrue(isValid);
        verify(paymentValidationService).isPaymentMethodValid(PaymentMethod.UPI, BigDecimal.valueOf(100.00));
    }
}
