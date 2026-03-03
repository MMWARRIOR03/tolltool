package com.example.tollTool.controller;

import com.example.tollTool.entity.VehicleType;
import com.example.tollTool.service.DynamicPricingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * REST Controller for dynamic pricing operations.
 * Provides endpoints for pricing multiplier calculations and traffic/weather data updates.
 */
@RestController
@RequestMapping("/api/pricing")
@RequiredArgsConstructor
@Validated
@Slf4j
public class DynamicPricingController {

    private final DynamicPricingService dynamicPricingService;

    /**
     * Get current pricing multiplier for a toll zone and vehicle type
     */
    @GetMapping("/multiplier/{tollZoneId}")
    public ResponseEntity<DynamicPricingService.PricingMultiplier> getPricingMultiplier(
            @PathVariable UUID tollZoneId,
            @RequestParam VehicleType vehicleType) {
        
        log.info("Getting pricing multiplier for zone {} and vehicle type {}", tollZoneId, vehicleType);
        
        DynamicPricingService.PricingMultiplier multiplier = 
                dynamicPricingService.calculatePricingMultiplier(tollZoneId, vehicleType);
        
        return ResponseEntity.ok(multiplier);
    }

    /**
     * Get pricing summary for a toll zone
     */
    @GetMapping("/summary/{tollZoneId}")
    public ResponseEntity<DynamicPricingService.PricingSummary> getPricingSummary(
            @PathVariable UUID tollZoneId) {
        
        log.info("Getting pricing summary for zone {}", tollZoneId);
        
        DynamicPricingService.PricingSummary summary = 
                dynamicPricingService.getPricingSummary(tollZoneId);
        
        return ResponseEntity.ok(summary);
    }

    /**
     * Update traffic density for a toll zone
     */
    @PostMapping("/traffic/{tollZoneId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SYSTEM')")
    public ResponseEntity<String> updateTrafficDensity(
            @PathVariable UUID tollZoneId,
            @Valid @RequestBody TrafficUpdateRequest request) {
        
        log.info("Updating traffic density for zone {}: {} vehicles / {} capacity", 
                tollZoneId, request.getVehicleCount(), request.getCapacity());
        
        dynamicPricingService.updateTrafficDensity(tollZoneId, request.getVehicleCount(), request.getCapacity());
        
        return ResponseEntity.ok("Traffic density updated successfully");
    }

    /**
     * Update weather data for a toll zone
     */
    @PostMapping("/weather/{tollZoneId}")
    @PreAuthorize("hasRole('ADMIN') or hasRole('SYSTEM')")
    public ResponseEntity<String> updateWeatherData(
            @PathVariable UUID tollZoneId,
            @Valid @RequestBody WeatherUpdateRequest request) {
        
        log.info("Updating weather data for zone {}: {} ({}°C, {}km visibility)", 
                tollZoneId, request.getCondition(), request.getTemperature(), request.getVisibility());
        
        dynamicPricingService.updateWeatherData(tollZoneId, request.getCondition(), 
                request.getTemperature(), request.getVisibility());
        
        return ResponseEntity.ok("Weather data updated successfully");
    }

    /**
     * Apply weather adjustment to a base price
     */
    @PostMapping("/weather-adjustment")
    public ResponseEntity<WeatherAdjustmentResponse> applyWeatherAdjustment(
            @Valid @RequestBody WeatherAdjustmentRequest request) {
        
        log.debug("Applying weather adjustment to base price {} for condition {}", 
                request.getBasePrice(), request.getWeatherCondition());
        
        BigDecimal adjustedPrice = dynamicPricingService.applyWeatherAdjustment(
                request.getBasePrice(), request.getWeatherCondition());
        
        WeatherAdjustmentResponse response = WeatherAdjustmentResponse.builder()
                .basePrice(request.getBasePrice())
                .weatherCondition(request.getWeatherCondition())
                .adjustedPrice(adjustedPrice)
                .adjustmentPercentage(calculateAdjustmentPercentage(request.getBasePrice(), adjustedPrice))
                .build();
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get current traffic density for a toll zone
     */
    @GetMapping("/traffic/{tollZoneId}")
    public ResponseEntity<TrafficDensityResponse> getTrafficDensity(
            @PathVariable UUID tollZoneId) {
        
        int density = dynamicPricingService.getCurrentTrafficDensity(tollZoneId);
        
        TrafficDensityResponse response = TrafficDensityResponse.builder()
                .tollZoneId(tollZoneId)
                .densityPercentage(density)
                .status(getTrafficStatus(density))
                .build();
        
        return ResponseEntity.ok(response);
    }

    /**
     * Get current weather condition for a toll zone
     */
    @GetMapping("/weather/{tollZoneId}")
    public ResponseEntity<WeatherConditionResponse> getWeatherCondition(
            @PathVariable UUID tollZoneId) {
        
        String condition = dynamicPricingService.getCurrentWeatherCondition(tollZoneId);
        
        WeatherConditionResponse response = WeatherConditionResponse.builder()
                .tollZoneId(tollZoneId)
                .condition(condition)
                .isAdverse(isAdverseWeather(condition))
                .build();
        
        return ResponseEntity.ok(response);
    }

    // Helper methods

    private BigDecimal calculateAdjustmentPercentage(BigDecimal basePrice, BigDecimal adjustedPrice) {
        if (basePrice == null || basePrice.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        
        return adjustedPrice.subtract(basePrice)
                .divide(basePrice, 4, BigDecimal.ROUND_HALF_UP)
                .multiply(BigDecimal.valueOf(100));
    }

    private String getTrafficStatus(int density) {
        if (density >= 80) return "HIGH";
        if (density >= 50) return "MODERATE";
        if (density >= 30) return "LOW";
        return "VERY_LOW";
    }

    private boolean isAdverseWeather(String condition) {
        if (condition == null) return false;
        String lower = condition.toLowerCase();
        return lower.contains("rain") || lower.contains("storm") || 
               lower.contains("fog") || lower.contains("snow");
    }

    // Request/Response DTOs

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class TrafficUpdateRequest {
        @NotNull(message = "Vehicle count cannot be null")
        @Min(value = 0, message = "Vehicle count cannot be negative")
        private Integer vehicleCount;

        @NotNull(message = "Capacity cannot be null")
        @Min(value = 1, message = "Capacity must be at least 1")
        private Integer capacity;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class WeatherUpdateRequest {
        @NotBlank(message = "Weather condition cannot be blank")
        @Size(max = 50, message = "Weather condition cannot exceed 50 characters")
        private String condition;

        @NotNull(message = "Temperature cannot be null")
        @DecimalMin(value = "-50.0", message = "Temperature cannot be below -50°C")
        @DecimalMax(value = "60.0", message = "Temperature cannot exceed 60°C")
        private Double temperature;

        @NotNull(message = "Visibility cannot be null")
        @DecimalMin(value = "0.0", message = "Visibility cannot be negative")
        @DecimalMax(value = "50.0", message = "Visibility cannot exceed 50km")
        private Double visibility;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class WeatherAdjustmentRequest {
        @NotNull(message = "Base price cannot be null")
        @DecimalMin(value = "0.0", message = "Base price cannot be negative")
        private BigDecimal basePrice;

        @NotBlank(message = "Weather condition cannot be blank")
        private String weatherCondition;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class WeatherAdjustmentResponse {
        private BigDecimal basePrice;
        private String weatherCondition;
        private BigDecimal adjustedPrice;
        private BigDecimal adjustmentPercentage;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class TrafficDensityResponse {
        private UUID tollZoneId;
        private Integer densityPercentage;
        private String status;
    }

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class WeatherConditionResponse {
        private UUID tollZoneId;
        private String condition;
        private Boolean isAdverse;
    }
}