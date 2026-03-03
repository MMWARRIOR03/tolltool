package com.example.tollTool.dto.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

/**
 * Event published when toll is calculated.
 * Placeholder implementation for event system completeness.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class TollCalculatedEvent extends TollSystemEvent {
    
    private String transactionId;
    private BigDecimal amount;
    private String routeSegmentId;
    
    @Override
    public String getRoutingKey() {
        return "toll.calculated";
    }
    
    @Override
    public String getExchange() {
        return "toll.system.exchange";
    }
}