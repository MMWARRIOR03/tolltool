package com.example.tollTool.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Request DTO for toll reporting operations.
 * Used for generating various toll collection reports.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TollReportRequest {

    @NotNull(message = "Start date cannot be null")
    private LocalDateTime startDate;
    
    @NotNull(message = "End date cannot be null")
    private LocalDateTime endDate;
    
    private List<String> vehicleIds;
    private List<UUID> tollZoneIds;
    private String reportType; // REVENUE, TRAFFIC, FRAUD, SUMMARY
    private String groupBy; // DAY, WEEK, MONTH, ZONE, VEHICLE
    private boolean includeDetails;
    private String format; // JSON, CSV, PDF
}