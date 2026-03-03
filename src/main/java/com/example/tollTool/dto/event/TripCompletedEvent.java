package com.example.tollTool.dto.event;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;

/**
 * Event published when a trip is completed and toll is charged.
 * Used to trigger mobile notifications for trip completion.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class TripCompletedEvent extends TollSystemEvent {
    
    private String transactionId;
    private String routeSegmentId;
    private BigDecimal tollAmount;
    private BigDecimal distanceKm;
    private String tollZoneName;
    private String entryPoint;
    private String exitPoint;
    private String userId;
    
    @Override
    public String getRoutingKey() {
        return "trip.completed";
    }
    
    @Override
    public String getExchange() {
        return "toll.system.exchange";
    }
}