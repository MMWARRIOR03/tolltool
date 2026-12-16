package com.example.tollTool.dto.event;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Base class for all toll system events.
 * Uses Jackson polymorphic serialization for event type handling.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "eventType")
@JsonSubTypes({
    @JsonSubTypes.Type(value = LocationUpdateEvent.class, name = "LOCATION_UPDATE"),
    @JsonSubTypes.Type(value = TollCalculatedEvent.class, name = "TOLL_CALCULATED"),
    @JsonSubTypes.Type(value = PaymentProcessedEvent.class, name = "PAYMENT_PROCESSED"),
    @JsonSubTypes.Type(value = FraudDetectedEvent.class, name = "FRAUD_DETECTED"),
    @JsonSubTypes.Type(value = FraudResolvedEvent.class, name = "FRAUD_RESOLVED"),
    @JsonSubTypes.Type(value = VehicleSuspendedEvent.class, name = "VEHICLE_SUSPENDED")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public abstract class TollSystemEvent {
    
    @lombok.Builder.Default
    private String eventId = UUID.randomUUID().toString();
    private String vehicleId;
    @lombok.Builder.Default
    private LocalDateTime timestamp = LocalDateTime.now();
    private String eventType;
    private String source;
    
    /**
     * Get the routing key for this event type
     * @return the routing key for message routing
     */
    public abstract String getRoutingKey();
    
    /**
     * Get the exchange name for this event type
     * @return the exchange name for message routing
     */
    public abstract String getExchange();
}
