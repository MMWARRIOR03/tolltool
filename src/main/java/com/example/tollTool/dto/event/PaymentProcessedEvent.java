package com.example.tollTool.dto.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

/**
 * Event published when payment is processed.
 * Placeholder implementation for event system completeness.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class PaymentProcessedEvent extends TollSystemEvent {
    
    private String transactionId;
    private BigDecimal amount;
    private String paymentStatus;
    
    @Override
    public String getRoutingKey() {
        return "payment.processed";
    }
    
    @Override
    public String getExchange() {
        return "payment.exchange";
    }
}