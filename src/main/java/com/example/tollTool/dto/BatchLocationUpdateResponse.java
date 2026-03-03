package com.example.tollTool.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Response DTO for batch location update operations.
 * Contains processing results, statistics, and individual response details.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BatchLocationUpdateResponse {

    /**
     * Unique identifier for the batch that was processed
     */
    private String batchId;

    /**
     * Total number of location update requests in the batch
     */
    private Integer totalRequests;

    /**
     * Number of successfully processed location updates
     */
    private Integer successfulUpdates;

    /**
     * Number of failed location updates
     */
    private Integer failedUpdates;

    /**
     * Total processing time in milliseconds
     */
    private Long processingTimeMs;

    /**
     * Timestamp when the batch processing completed
     */
    @Builder.Default
    private LocalDateTime timestamp = LocalDateTime.now();

    /**
     * Individual responses for each location update
     */
    private List<LocationUpdateResponse> responses;

    /**
     * Error message if batch processing failed completely
     */
    private String error;

    /**
     * Warning messages during batch processing
     */
    private List<String> warnings;

    /**
     * Additional processing statistics
     */
    private Map<String, Object> statistics;

    /**
     * Whether the batch was processed asynchronously
     */
    @Builder.Default
    private Boolean processedAsync = false;

    /**
     * Calculate success rate as percentage
     * @return success rate (0-100)
     */
    public double getSuccessRate() {
        if (totalRequests == null || totalRequests == 0) {
            return 0.0;
        }
        
        int successful = successfulUpdates != null ? successfulUpdates : 0;
        return (double) successful / totalRequests * 100.0;
    }

    /**
     * Calculate failure rate as percentage
     * @return failure rate (0-100)
     */
    public double getFailureRate() {
        return 100.0 - getSuccessRate();
    }

    /**
     * Calculate average processing time per request
     * @return average processing time in milliseconds
     */
    public double getAverageProcessingTimeMs() {
        if (totalRequests == null || totalRequests == 0 || processingTimeMs == null) {
            return 0.0;
        }
        
        return (double) processingTimeMs / totalRequests;
    }

    /**
     * Calculate throughput (requests per second)
     * @return throughput in requests per second
     */
    public double getThroughputRps() {
        if (processingTimeMs == null || processingTimeMs == 0 || totalRequests == null) {
            return 0.0;
        }
        
        return (double) totalRequests / (processingTimeMs / 1000.0);
    }

    /**
     * Check if the batch processing was completely successful
     * @return true if all updates were successful
     */
    public boolean isCompletelySuccessful() {
        return error == null && 
               failedUpdates != null && 
               failedUpdates == 0 && 
               successfulUpdates != null && 
               successfulUpdates.equals(totalRequests);
    }

    /**
     * Check if the batch processing had any failures
     * @return true if there were any failures
     */
    public boolean hasFailures() {
        return error != null || (failedUpdates != null && failedUpdates > 0);
    }

    /**
     * Check if the batch processing had any warnings
     * @return true if there were any warnings
     */
    public boolean hasWarnings() {
        return warnings != null && !warnings.isEmpty();
    }

    /**
     * Get responses grouped by status
     * @return map of status to list of responses
     */
    public Map<String, List<LocationUpdateResponse>> getResponsesByStatus() {
        if (responses == null) {
            return Map.of();
        }
        
        return responses.stream()
            .collect(Collectors.groupingBy(LocationUpdateResponse::getStatus));
    }

    /**
     * Get responses for a specific vehicle
     * @param vehicleId the vehicle ID
     * @return list of responses for the vehicle
     */
    public List<LocationUpdateResponse> getResponsesForVehicle(String vehicleId) {
        if (responses == null || vehicleId == null) {
            return List.of();
        }
        
        return responses.stream()
            .filter(response -> vehicleId.equals(response.getVehicleId()))
            .collect(Collectors.toList());
    }

    /**
     * Get count of responses by status
     * @return map of status to count
     */
    public Map<String, Long> getResponseCountsByStatus() {
        if (responses == null) {
            return Map.of();
        }
        
        return responses.stream()
            .collect(Collectors.groupingBy(
                LocationUpdateResponse::getStatus,
                Collectors.counting()
            ));
    }

    /**
     * Get list of unique vehicle IDs in the batch
     * @return list of unique vehicle IDs
     */
    public List<String> getUniqueVehicleIds() {
        if (responses == null) {
            return List.of();
        }
        
        return responses.stream()
            .map(LocationUpdateResponse::getVehicleId)
            .distinct()
            .collect(Collectors.toList());
    }

    /**
     * Get processing summary as a formatted string
     * @return processing summary
     */
    public String getProcessingSummary() {
        return String.format(
            "Batch %s: %d/%d successful (%.1f%%) in %d ms (%.1f req/s)",
            batchId,
            successfulUpdates != null ? successfulUpdates : 0,
            totalRequests != null ? totalRequests : 0,
            getSuccessRate(),
            processingTimeMs != null ? processingTimeMs : 0,
            getThroughputRps()
        );
    }

    /**
     * Create a successful batch response
     * @param batchId the batch ID
     * @param totalRequests total number of requests
     * @param successfulUpdates number of successful updates
     * @param processingTimeMs processing time in milliseconds
     * @param responses individual responses
     * @return successful batch response
     */
    public static BatchLocationUpdateResponse success(
            String batchId,
            int totalRequests,
            int successfulUpdates,
            long processingTimeMs,
            List<LocationUpdateResponse> responses) {
        
        return BatchLocationUpdateResponse.builder()
            .batchId(batchId)
            .totalRequests(totalRequests)
            .successfulUpdates(successfulUpdates)
            .failedUpdates(totalRequests - successfulUpdates)
            .processingTimeMs(processingTimeMs)
            .responses(responses)
            .timestamp(LocalDateTime.now())
            .build();
    }

    /**
     * Create an error batch response
     * @param batchId the batch ID
     * @param totalRequests total number of requests
     * @param error error message
     * @return error batch response
     */
    public static BatchLocationUpdateResponse error(String batchId, int totalRequests, String error) {
        return BatchLocationUpdateResponse.builder()
            .batchId(batchId)
            .totalRequests(totalRequests)
            .successfulUpdates(0)
            .failedUpdates(totalRequests)
            .processingTimeMs(0L)
            .error(error)
            .timestamp(LocalDateTime.now())
            .build();
    }

    /**
     * Create a partial success batch response
     * @param batchId the batch ID
     * @param totalRequests total number of requests
     * @param successfulUpdates number of successful updates
     * @param processingTimeMs processing time in milliseconds
     * @param responses individual responses
     * @param warnings warning messages
     * @return partial success batch response
     */
    public static BatchLocationUpdateResponse partialSuccess(
            String batchId,
            int totalRequests,
            int successfulUpdates,
            long processingTimeMs,
            List<LocationUpdateResponse> responses,
            List<String> warnings) {
        
        return BatchLocationUpdateResponse.builder()
            .batchId(batchId)
            .totalRequests(totalRequests)
            .successfulUpdates(successfulUpdates)
            .failedUpdates(totalRequests - successfulUpdates)
            .processingTimeMs(processingTimeMs)
            .responses(responses)
            .warnings(warnings)
            .timestamp(LocalDateTime.now())
            .build();
    }
}