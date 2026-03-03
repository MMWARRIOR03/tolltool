package com.example.tollTool.dto.event;

import com.example.tollTool.entity.FraudType;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Event published when a vehicle is suspended due to fraud.
 * Triggers notifications and system-wide vehicle status updates.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class VehicleSuspendedEvent extends TollSystemEvent {
    
    private UUID alertId;
    private FraudType fraudType;
    private String reason;
    private LocalDateTime suspendedAt;
    private String suspendedBy;
    private Integer suspensionDurationDays;
    
    @Override
    public String getRoutingKey() {
        return "vehicle.suspended";
    }
    
    @Override
    public String getExchange() {
        return "fraud.detection.exchange";
    }
}