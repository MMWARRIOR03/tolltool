package com.example.tollTool.dto.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

/**
 * Event published when GPS location is updated.
 * Placeholder implementation for event system completeness.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class LocationUpdateEvent extends TollSystemEvent {
    
    private BigDecimal latitude;
    private BigDecimal longitude;
    private BigDecimal speed;
    private String previousZone;
    private String currentZone;
    
    @Override
    public String getRoutingKey() {
        return "gps.location.update";
    }
    
    @Override
    public String getExchange() {
        return "toll.system.exchange";
    }
}