package com.example.tollTool.dto;

import com.example.tollTool.entity.FraudType;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * DTO representing the result of fraud analysis for GPS location data.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FraudAnalysisResult {

    /**
     * Whether fraud was detected
     */
    private boolean fraudDetected;

    /**
     * List of detected fraud types
     */
    private List<FraudType> detectedFraudTypes;

    /**
     * Overall fraud severity score (1-10)
     */
    @Builder.Default
    private Integer severityScore = 1;

    /**
     * Detailed analysis results for each fraud type
     */
    private Map<FraudType, String> analysisDetails;

    /**
     * Evidence data supporting the fraud detection
     */
    private String evidence;

    /**
     * Confidence level of the fraud detection (0.0 to 1.0)
     */
    @Builder.Default
    private BigDecimal confidence = BigDecimal.ZERO;

    /**
     * Timestamp when the analysis was performed
     */
    @Builder.Default
    private LocalDateTime analysisTimestamp = LocalDateTime.now();

    /**
     * Recommended action based on the fraud analysis
     */
    private String recommendedAction;

    /**
     * Additional metadata about the analysis
     */
    private Map<String, Object> metadata;

    /**
     * Check if this result indicates high-risk fraud
     * @return true if severity score is 8 or higher
     */
    public boolean isHighRisk() {
        return severityScore != null && severityScore >= 8;
    }

    /**
     * Check if this result indicates critical fraud requiring immediate action
     * @return true if severity score is 10
     */
    public boolean isCritical() {
        return severityScore != null && severityScore == 10;
    }

    /**
     * Check if the confidence level is high enough for automated action
     * @return true if confidence is 0.8 or higher
     */
    public boolean hasHighConfidence() {
        return confidence != null && confidence.compareTo(BigDecimal.valueOf(0.8)) >= 0;
    }

    /**
     * Get a summary of the fraud analysis result
     * @return formatted summary string
     */
    public String getSummary() {
        if (!fraudDetected) {
            return "No fraud detected";
        }
        
        return String.format("Fraud detected: %s (Severity: %d, Confidence: %.2f)", 
                           detectedFraudTypes, severityScore, confidence);
    }
}