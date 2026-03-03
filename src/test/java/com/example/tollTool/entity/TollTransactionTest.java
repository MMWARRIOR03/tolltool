package com.example.tollTool.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for TollTransaction entity.
 * Tests entity behavior, validation, and business logic methods.
 */
class TollTransactionTest {

    private TollTransaction tollTransaction;
    private UUID transactionId;
    private UUID routeSegmentId;
    private UUID tollZoneId;

    @BeforeEach
    void setUp() {
        transactionId = UUID.randomUUID();
        routeSegmentId = UUID.randomUUID();
        tollZoneId = UUID.randomUUID();
        
        tollTransaction = TollTransaction.builder()
                .transactionId(transactionId)
                .vehicleId("TEST001")
                .routeSegmentId(routeSegmentId)
                .tollZoneId(tollZoneId)
                .baseAmount(BigDecimal.valueOf(100.00))
                .dynamicMultiplier(BigDecimal.valueOf(1.2))
                .totalAmount(BigDecimal.valueOf(120.00))
                .distanceKm(BigDecimal.valueOf(10.5))
                .paymentStatus(PaymentStatus.PENDING)
                .transactionTime(LocalDateTime.now())
                .retryCount(0)
                .isDisputed(false)
                .build();
    }

    @Test
    @DisplayName("Should create toll transaction with valid data")
    void shouldCreateTollTransactionWithValidData() {
        assertNotNull(tollTransaction);
        assertEquals(transactionId, tollTransaction.getTransactionId());
        assertEquals("TEST001", tollTransaction.getVehicleId());
        assertEquals(routeSegmentId, tollTransaction.getRouteSegmentId());
        assertEquals(tollZoneId, tollTransaction.getTollZoneId());
        assertEquals(BigDecimal.valueOf(100.00), tollTransaction.getBaseAmount());
        assertEquals(BigDecimal.valueOf(1.2), tollTransaction.getDynamicMultiplier());
        assertEquals(BigDecimal.valueOf(120.00), tollTransaction.getTotalAmount());
        assertEquals(BigDecimal.valueOf(10.5), tollTransaction.getDistanceKm());
        assertEquals(PaymentStatus.PENDING, tollTransaction.getPaymentStatus());
        assertEquals(0, tollTransaction.getRetryCount());
        assertFalse(tollTransaction.getIsDisputed());
    }

    @Test
    @DisplayName("Should calculate total amount correctly")
    void shouldCalculateTotalAmountCorrectly() {
        tollTransaction.setBaseAmount(BigDecimal.valueOf(150.00));
        tollTransaction.setDynamicMultiplier(BigDecimal.valueOf(1.5));
        
        tollTransaction.calculateTotalAmount();
        
        assertEquals(0, BigDecimal.valueOf(225.00).compareTo(tollTransaction.getTotalAmount()));
    }

    @Test
    @DisplayName("Should calculate rate per kilometer correctly")
    void shouldCalculateRatePerKmCorrectly() {
        tollTransaction.setTotalAmount(BigDecimal.valueOf(120.00));
        tollTransaction.setDistanceKm(BigDecimal.valueOf(10.0));
        
        BigDecimal ratePerKm = tollTransaction.getRatePerKm();
        
        assertEquals(0, BigDecimal.valueOf(12.00).compareTo(ratePerKm));
    }

    @Test
    @DisplayName("Should return zero rate per km when distance is zero")
    void shouldReturnZeroRatePerKmWhenDistanceIsZero() {
        tollTransaction.setTotalAmount(BigDecimal.valueOf(120.00));
        tollTransaction.setDistanceKm(BigDecimal.ZERO);
        
        BigDecimal ratePerKm = tollTransaction.getRatePerKm();
        
        assertEquals(BigDecimal.ZERO, ratePerKm);
    }

    @Test
    @DisplayName("Should mark payment as completed correctly")
    void shouldMarkPaymentAsCompletedCorrectly() {
        String paymentRef = "PAY123456";
        String gatewayTxnId = "GTW789012";
        
        tollTransaction.markPaymentCompleted(paymentRef, gatewayTxnId);
        
        assertEquals(PaymentStatus.COMPLETED, tollTransaction.getPaymentStatus());
        assertEquals(paymentRef, tollTransaction.getPaymentReference());
        assertEquals(gatewayTxnId, tollTransaction.getGatewayTransactionId());
        assertNotNull(tollTransaction.getPaymentProcessedAt());
        assertNull(tollTransaction.getFailureReason());
    }

    @Test
    @DisplayName("Should mark payment as failed correctly")
    void shouldMarkPaymentAsFailedCorrectly() {
        String failureReason = "Insufficient funds";
        int initialRetryCount = tollTransaction.getRetryCount();
        
        tollTransaction.markPaymentFailed(failureReason);
        
        assertEquals(PaymentStatus.FAILED, tollTransaction.getPaymentStatus());
        assertEquals(failureReason, tollTransaction.getFailureReason());
        assertEquals(initialRetryCount + 1, tollTransaction.getRetryCount());
    }

    @Test
    @DisplayName("Should mark payment as processing correctly")
    void shouldMarkPaymentAsProcessingCorrectly() {
        String gatewayTxnId = "GTW789012";
        
        tollTransaction.markPaymentProcessing(gatewayTxnId);
        
        assertEquals(PaymentStatus.PROCESSING, tollTransaction.getPaymentStatus());
        assertEquals(gatewayTxnId, tollTransaction.getGatewayTransactionId());
    }

    @Test
    @DisplayName("Should cancel payment correctly")
    void shouldCancelPaymentCorrectly() {
        String reason = "User cancelled";
        
        tollTransaction.cancelPayment(reason);
        
        assertEquals(PaymentStatus.CANCELLED, tollTransaction.getPaymentStatus());
        assertEquals(reason, tollTransaction.getFailureReason());
    }

    @Test
    @DisplayName("Should refund payment when completed")
    void shouldRefundPaymentWhenCompleted() {
        tollTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        String refundReason = "Duplicate charge";
        
        tollTransaction.refundPayment(refundReason);
        
        assertEquals(PaymentStatus.REFUNDED, tollTransaction.getPaymentStatus());
        assertTrue(tollTransaction.getNotes().contains("Refunded: " + refundReason));
    }

    @Test
    @DisplayName("Should not refund payment when not completed")
    void shouldNotRefundPaymentWhenNotCompleted() {
        tollTransaction.setPaymentStatus(PaymentStatus.PENDING);
        String refundReason = "Duplicate charge";
        PaymentStatus originalStatus = tollTransaction.getPaymentStatus();
        
        tollTransaction.refundPayment(refundReason);
        
        assertEquals(originalStatus, tollTransaction.getPaymentStatus());
    }

    @Test
    @DisplayName("Should dispute transaction correctly")
    void shouldDisputeTransactionCorrectly() {
        String disputeReason = "Incorrect amount charged";
        
        tollTransaction.disputeTransaction(disputeReason);
        
        assertTrue(tollTransaction.getIsDisputed());
        assertEquals(disputeReason, tollTransaction.getDisputeReason());
        assertEquals(PaymentStatus.DISPUTED, tollTransaction.getPaymentStatus());
    }

    @Test
    @DisplayName("Should resolve dispute correctly")
    void shouldResolveDisputeCorrectly() {
        tollTransaction.setIsDisputed(true);
        tollTransaction.setDisputeReason("Original dispute");
        String resolution = "Amount verified as correct";
        
        tollTransaction.resolveDispute(resolution);
        
        assertFalse(tollTransaction.getIsDisputed());
        assertNull(tollTransaction.getDisputeReason());
        assertEquals(PaymentStatus.COMPLETED, tollTransaction.getPaymentStatus());
        assertTrue(tollTransaction.getNotes().contains("Dispute resolved: " + resolution));
    }

    @Test
    @DisplayName("Should check if payment can be retried")
    void shouldCheckIfPaymentCanBeRetried() {
        // Test with failed status and low retry count
        tollTransaction.setPaymentStatus(PaymentStatus.FAILED);
        tollTransaction.setRetryCount(1);
        assertTrue(tollTransaction.canRetry());
        
        // Test with failed status and high retry count
        tollTransaction.setRetryCount(5);
        assertFalse(tollTransaction.canRetry());
        
        // Test with completed status
        tollTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        tollTransaction.setRetryCount(1);
        assertFalse(tollTransaction.canRetry());
    }

    @Test
    @DisplayName("Should check payment status correctly")
    void shouldCheckPaymentStatusCorrectly() {
        // Test successful payment
        tollTransaction.setPaymentStatus(PaymentStatus.COMPLETED);
        assertTrue(tollTransaction.isPaymentSuccessful());
        assertFalse(tollTransaction.isPaymentInProgress());
        assertFalse(tollTransaction.isPaymentFailed());
        
        // Test in-progress payment
        tollTransaction.setPaymentStatus(PaymentStatus.PROCESSING);
        assertFalse(tollTransaction.isPaymentSuccessful());
        assertTrue(tollTransaction.isPaymentInProgress());
        assertFalse(tollTransaction.isPaymentFailed());
        
        // Test failed payment
        tollTransaction.setPaymentStatus(PaymentStatus.FAILED);
        assertFalse(tollTransaction.isPaymentSuccessful());
        assertFalse(tollTransaction.isPaymentInProgress());
        assertTrue(tollTransaction.isPaymentFailed());
    }

    @Test
    @DisplayName("Should check fraud risk correctly")
    void shouldCheckFraudRiskCorrectly() {
        // Test low fraud score
        tollTransaction.setFraudScore(BigDecimal.valueOf(0.3));
        assertFalse(tollTransaction.hasHighFraudRisk());
        
        // Test high fraud score
        tollTransaction.setFraudScore(BigDecimal.valueOf(0.8));
        assertTrue(tollTransaction.hasHighFraudRisk());
        
        // Test null fraud score
        tollTransaction.setFraudScore(null);
        assertFalse(tollTransaction.hasHighFraudRisk());
    }

    @Test
    @DisplayName("Should check significant amount correctly")
    void shouldCheckSignificantAmountCorrectly() {
        // Test small amount
        tollTransaction.setTotalAmount(BigDecimal.valueOf(100.00));
        assertFalse(tollTransaction.isSignificantAmount());
        
        // Test large amount
        tollTransaction.setTotalAmount(BigDecimal.valueOf(600.00));
        assertTrue(tollTransaction.isSignificantAmount());
    }

    @Test
    @DisplayName("Should calculate surcharge amount correctly")
    void shouldCalculateSurchargeAmountCorrectly() {
        tollTransaction.setBaseAmount(BigDecimal.valueOf(100.00));
        tollTransaction.setTotalAmount(BigDecimal.valueOf(120.00));
        
        BigDecimal surcharge = tollTransaction.getSurchargeAmount();
        
        assertEquals(BigDecimal.valueOf(20.00), surcharge);
    }

    @Test
    @DisplayName("Should calculate percentage change correctly")
    void shouldCalculatePercentageChangeCorrectly() {
        tollTransaction.setBaseAmount(BigDecimal.valueOf(100.00));
        tollTransaction.setTotalAmount(BigDecimal.valueOf(120.00));
        
        BigDecimal percentageChange = tollTransaction.getPercentageChange();
        
        assertEquals(0, BigDecimal.valueOf(20.0000).compareTo(percentageChange));
    }

    @Test
    @DisplayName("Should check if transaction is discounted")
    void shouldCheckIfTransactionIsDiscounted() {
        tollTransaction.setBaseAmount(BigDecimal.valueOf(100.00));
        tollTransaction.setTotalAmount(BigDecimal.valueOf(80.00));
        
        assertTrue(tollTransaction.isDiscounted());
        assertFalse(tollTransaction.isSurgePrice());
    }

    @Test
    @DisplayName("Should check if transaction is surge priced")
    void shouldCheckIfTransactionIsSurgePrice() {
        tollTransaction.setBaseAmount(BigDecimal.valueOf(100.00));
        tollTransaction.setTotalAmount(BigDecimal.valueOf(150.00));
        
        assertTrue(tollTransaction.isSurgePrice());
        assertFalse(tollTransaction.isDiscounted());
    }

    @Test
    @DisplayName("Should add notes correctly")
    void shouldAddNotesCorrectly() {
        // Add first note
        tollTransaction.addNote("First note");
        assertEquals("First note", tollTransaction.getNotes());
        
        // Add second note
        tollTransaction.addNote("Second note");
        assertEquals("First note; Second note", tollTransaction.getNotes());
        
        // Try to add empty note
        tollTransaction.addNote("");
        assertEquals("First note; Second note", tollTransaction.getNotes());
    }

    @Test
    @DisplayName("Should set fraud score and add note for high risk")
    void shouldSetFraudScoreAndAddNoteForHighRisk() {
        BigDecimal highFraudScore = BigDecimal.valueOf(0.85);
        
        tollTransaction.setFraudScore(highFraudScore);
        
        assertEquals(highFraudScore, tollTransaction.getFraudScore());
        assertTrue(tollTransaction.getNotes().contains("High fraud risk detected"));
        assertTrue(tollTransaction.getNotes().contains("0.85"));
    }

    @Test
    @DisplayName("Should generate transaction info string correctly")
    void shouldGenerateTransactionInfoStringCorrectly() {
        String info = tollTransaction.getTransactionInfo();
        
        assertTrue(info.contains("Vehicle TEST001"));
        assertTrue(info.contains("₹120.00"));
        assertTrue(info.contains("10.50 km"));
        assertTrue(info.contains("Pending"));
    }
}