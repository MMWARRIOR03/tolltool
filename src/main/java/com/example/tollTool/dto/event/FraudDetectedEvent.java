package com.example.tollTool.dto.event;

import com.example.tollTool.entity.FraudType;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Event published when fraud is detected in the toll system.
 * Contains details about the fraud incident and recommended actions.
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class FraudDetectedEvent extends TollSystemEvent {
    
    private UUID alertId;
    private List<FraudType> fraudTypes;
    private Integer severityScore;
    private BigDecimal confidence;
    private String description;
    private String evidence;
    private String recommendedAction;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private LocalDateTime detectedAt;
    private Map<String, Object> metadata;
    
    @Override
    public String getRoutingKey() {
        return "fraud.detected";
    }
    
    @Override
    public String getExchange() {
        return "fraud.detection.exchange";
    }
    
    /**
     * Check if this fraud event requires immediate action
     * @return true if severity is 8 or higher
     */
    public boolean requiresImmediateAction() {
        return severityScore != null && severityScore >= 8;
    }
    
    /**
     * Check if this fraud event is critical
     * @return true if severity is 10
     */
    public boolean isCritical() {
        return severityScore != null && severityScore == 10;
    }
    
    /**
     * Get the primary fraud type (highest severity)
     * @return the primary fraud type or null if no fraud types
     */
    public FraudType getPrimaryFraudType() {
        if (fraudTypes == null || fraudTypes.isEmpty()) {
            return null;
        }
        
        // Return the first fraud type as primary (could be enhanced with priority logic)
        return fraudTypes.get(0);
    }
}