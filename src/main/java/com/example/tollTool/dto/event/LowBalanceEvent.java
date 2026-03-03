package com.example.tollTool.dto.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

/**
 * Event published when user's account balance drops below threshold.
 * Used to trigger low balance alert notifications.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class LowBalanceEvent extends TollSystemEvent {
    
    private String userId;
    private BigDecimal currentBalance;
    private BigDecimal threshold;
    private String userEmail;
    private String userPhone;
    private boolean phoneVerified;
    
    @Override
    public String getRoutingKey() {
        return "balance.low";
    }
    
    @Override
    public String getExchange() {
        return "user.exchange";
    }
}