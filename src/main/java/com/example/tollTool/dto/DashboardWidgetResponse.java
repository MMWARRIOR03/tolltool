package com.example.tollTool.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Response DTO for dashboard widget data
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardWidgetResponse {
    private String widgetType;
    private String title;
    private String description;
    private Map<String, Object> data;
    private Map<String, String> configuration;
    private LocalDateTime timestamp;
    private String status;
    private String error;
    
    public static DashboardWidgetResponse success(String widgetType, String title, Map<String, Object> data) {
        return DashboardWidgetResponse.builder()
                .widgetType(widgetType)
                .title(title)
                .data(data)
                .timestamp(LocalDateTime.now())
                .status("SUCCESS")
                .build();
    }
    
    public static DashboardWidgetResponse error(String widgetType, String error) {
        return DashboardWidgetResponse.builder()
                .widgetType(widgetType)
                .error(error)
                .timestamp(LocalDateTime.now())
                .status("ERROR")
                .build();
    }
}