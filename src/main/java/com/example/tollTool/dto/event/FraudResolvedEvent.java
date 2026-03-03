package com.example.tollTool.dto.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Event published when a fraud alert is resolved.
 * Used for audit trails and notification purposes.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class FraudResolvedEvent extends TollSystemEvent {
    
    private UUID alertId;
    private String resolvedBy;
    private String resolutionNotes;
    private LocalDateTime resolvedAt;
    private String resolutionAction;
    
    @Override
    public String getRoutingKey() {
        return "fraud.resolved";
    }
    
    @Override
    public String getExchange() {
        return "fraud.detection.exchange";
    }
}