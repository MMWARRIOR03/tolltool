package com.example.tollTool.service;

import com.example.tollTool.dto.event.PaymentProcessedEvent;
import com.example.tollTool.dto.event.LowBalanceEvent;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.entity.TollTransaction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Specialized service for publishing payment-related events to RabbitMQ.
 * Handles payment processing, failures, retries, and balance notifications.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Publish a payment processed event for successful payments
     * @param tollTransaction the toll transaction that was paid
     * @param paymentMethod the payment method used (UPI, CREDIT_CARD, FASTAG)
     * @param gatewayTransactionId the gateway transaction ID
     */
    public void publishPaymentSuccessEvent(TollTransaction tollTransaction, String paymentMethod, String gatewayTransactionId) {
        try {
            PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventType("PAYMENT_PROCESSED")
                .vehicleId(tollTransaction.getVehicleId())
                .source("PaymentService")
                .transactionId(tollTransaction.getTransactionId().toString())
                .amount(tollTransaction.getTotalAmount())
                .paymentStatus("SUCCESS")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published payment success event: transactionId={}, vehicleId={}, amount={}, method={}, gatewayId={}", 
                    tollTransaction.getTransactionId(), tollTransaction.getVehicleId(), 
                    tollTransaction.getTotalAmount(), paymentMethod, gatewayTransactionId);

        } catch (Exception e) {
            log.error("Failed to publish payment success event for transaction: {}", 
                    tollTransaction.getTransactionId(), e);
        }
    }

    /**
     * Publish a payment failed event for failed payments
     * @param transactionId the transaction ID
     * @param vehicleId the vehicle ID
     * @param amount the payment amount
     * @param paymentMethod the payment method used
     * @param failureReason the reason for payment failure
     * @param retryAttempt the current retry attempt number
     */
    public void publishPaymentFailureEvent(String transactionId, String vehicleId, BigDecimal amount, 
                                         String paymentMethod, String failureReason, int retryAttempt) {
        try {
            PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventType("PAYMENT_FAILED")
                .vehicleId(vehicleId)
                .source("PaymentService")
                .transactionId(transactionId)
                .amount(amount)
                .paymentStatus("FAILED")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "payment.failed",
                event
            );

            log.warn("Published payment failure event: transactionId={}, vehicleId={}, amount={}, method={}, reason={}, attempt={}", 
                    transactionId, vehicleId, amount, paymentMethod, failureReason, retryAttempt);

        } catch (Exception e) {
            log.error("Failed to publish payment failure event for transaction: {}", transactionId, e);
        }
    }

    /**
     * Publish a payment retry event when payment is being retried
     * @param transactionId the transaction ID
     * @param vehicleId the vehicle ID
     * @param amount the payment amount
     * @param retryAttempt the retry attempt number
     * @param nextRetryTime the next scheduled retry time
     */
    public void publishPaymentRetryEvent(String transactionId, String vehicleId, BigDecimal amount, 
                                       int retryAttempt, LocalDateTime nextRetryTime) {
        try {
            PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventType("PAYMENT_RETRY")
                .vehicleId(vehicleId)
                .source("PaymentRetryService")
                .transactionId(transactionId)
                .amount(amount)
                .paymentStatus("RETRY_SCHEDULED")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "payment.retry",
                event
            );

            log.info("Published payment retry event: transactionId={}, vehicleId={}, attempt={}, nextRetry={}", 
                    transactionId, vehicleId, retryAttempt, nextRetryTime);

        } catch (Exception e) {
            log.error("Failed to publish payment retry event for transaction: {}", transactionId, e);
        }
    }

    /**
     * Publish a payment timeout event when payment processing times out
     * @param transactionId the transaction ID
     * @param vehicleId the vehicle ID
     * @param amount the payment amount
     * @param timeoutDurationMs the timeout duration in milliseconds
     */
    public void publishPaymentTimeoutEvent(String transactionId, String vehicleId, BigDecimal amount, long timeoutDurationMs) {
        try {
            PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventType("PAYMENT_TIMEOUT")
                .vehicleId(vehicleId)
                .source("PaymentService")
                .transactionId(transactionId)
                .amount(amount)
                .paymentStatus("TIMEOUT")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "payment.timeout",
                event
            );

            log.warn("Published payment timeout event: transactionId={}, vehicleId={}, amount={}, timeout={}ms", 
                    transactionId, vehicleId, amount, timeoutDurationMs);

        } catch (Exception e) {
            log.error("Failed to publish payment timeout event for transaction: {}", transactionId, e);
        }
    }

    /**
     * Publish a low balance event when user account balance is low
     * @param userId the user ID
     * @param vehicleId the vehicle ID
     * @param currentBalance the current account balance
     * @param threshold the low balance threshold
     * @param lastNotificationTime the last time user was notified (null if first time)
     */
    public void publishLowBalanceEvent(String userId, String vehicleId, BigDecimal currentBalance, 
                                     BigDecimal threshold, LocalDateTime lastNotificationTime) {
        try {
            LowBalanceEvent event = LowBalanceEvent.builder()
                .eventType("LOW_BALANCE")
                .vehicleId(vehicleId)
                .source("BalanceMonitoringService")
                .userId(userId)
                .currentBalance(currentBalance)
                .threshold(threshold)
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                event.getRoutingKey(),
                event
            );

            log.info("Published low balance event: userId={}, vehicleId={}, balance={}, threshold={}, lastNotified={}", 
                    userId, vehicleId, currentBalance, threshold, lastNotificationTime);

        } catch (Exception e) {
            log.error("Failed to publish low balance event for user: {}", userId, e);
        }
    }

    /**
     * Publish a payment gateway down event when payment gateway is unavailable
     * @param gatewayName the name of the payment gateway
     * @param errorMessage the error message from the gateway
     * @param affectedTransactions number of transactions affected
     */
    public void publishPaymentGatewayDownEvent(String gatewayName, String errorMessage, int affectedTransactions) {
        try {
            PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventType("PAYMENT_GATEWAY_DOWN")
                .vehicleId("SYSTEM")
                .source("PaymentGatewayFactory")
                .transactionId("GATEWAY_ALERT")
                .amount(BigDecimal.ZERO)
                .paymentStatus("GATEWAY_DOWN")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "payment.gateway.down",
                event
            );

            log.error("Published payment gateway down event: gateway={}, error={}, affectedTransactions={}", 
                    gatewayName, errorMessage, affectedTransactions);

        } catch (Exception e) {
            log.error("Failed to publish payment gateway down event for gateway: {}", gatewayName, e);
        }
    }

    /**
     * Publish a payment gateway restored event when payment gateway is back online
     * @param gatewayName the name of the payment gateway
     * @param downDurationMs the duration the gateway was down in milliseconds
     * @param pendingTransactions number of pending transactions to process
     */
    public void publishPaymentGatewayRestoredEvent(String gatewayName, long downDurationMs, int pendingTransactions) {
        try {
            PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventType("PAYMENT_GATEWAY_RESTORED")
                .vehicleId("SYSTEM")
                .source("PaymentGatewayFactory")
                .transactionId("GATEWAY_RESTORED")
                .amount(BigDecimal.ZERO)
                .paymentStatus("GATEWAY_RESTORED")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "payment.gateway.restored",
                event
            );

            log.info("Published payment gateway restored event: gateway={}, downtime={}ms, pendingTransactions={}", 
                    gatewayName, downDurationMs, pendingTransactions);

        } catch (Exception e) {
            log.error("Failed to publish payment gateway restored event for gateway: {}", gatewayName, e);
        }
    }

    /**
     * Publish a refund processed event when a refund is issued
     * @param originalTransactionId the original transaction ID
     * @param refundTransactionId the refund transaction ID
     * @param vehicleId the vehicle ID
     * @param refundAmount the refund amount
     * @param refundReason the reason for refund
     */
    public void publishRefundProcessedEvent(String originalTransactionId, String refundTransactionId, 
                                          String vehicleId, BigDecimal refundAmount, String refundReason) {
        try {
            PaymentProcessedEvent event = PaymentProcessedEvent.builder()
                .eventType("REFUND_PROCESSED")
                .vehicleId(vehicleId)
                .source("PaymentService")
                .transactionId(refundTransactionId)
                .amount(refundAmount)
                .paymentStatus("REFUNDED")
                .timestamp(LocalDateTime.now())
                .build();

            rabbitTemplate.convertAndSend(
                event.getExchange(),
                "payment.refund.processed",
                event
            );

            log.info("Published refund processed event: originalTxn={}, refundTxn={}, vehicleId={}, amount={}, reason={}", 
                    originalTransactionId, refundTransactionId, vehicleId, refundAmount, refundReason);

        } catch (Exception e) {
            log.error("Failed to publish refund processed event for transaction: {}", refundTransactionId, e);
        }
    }
}