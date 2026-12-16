package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.PricingRuleRepository;
import com.example.tollTool.repository.TollZoneRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for dynamic pricing calculations based on traffic, time, weather, and event conditions.
 * Implements real-time pricing adjustments according to requirements 3.1, 3.2, 3.3, 3.4.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DynamicPricingService {

    private final PricingRuleRepository pricingRuleRepository;
    private final TollZoneRepository tollZoneRepository;
    
    // In-memory cache for traffic density data
    private final Map<UUID, TrafficData> trafficDensityCache = new ConcurrentHashMap<>();
    
    // In-memory cache for weather data
    private final Map<UUID, WeatherData> weatherDataCache = new ConcurrentHashMap<>();
    
    // Constants for pricing calculations
    private static final BigDecimal MAX_TRAFFIC_MULTIPLIER = BigDecimal.valueOf(1.5); // 50% increase
    private static final BigDecimal MIN_TRAFFIC_MULTIPLIER = BigDecimal.valueOf(0.8); // 20% decrease
    private static final BigDecimal WEATHER_REDUCTION_MULTIPLIER = BigDecimal.valueOf(0.8); // 20% reduction
    private static final int HIGH_TRAFFIC_THRESHOLD = 80; // 80% capacity
    private static final int LOW_TRAFFIC_THRESHOLD = 30; // 30% capacity

    /**
     * Calculate comprehensive pricing multiplier for a toll zone
     * @param tollZoneId the toll zone ID
     * @param vehicleType the vehicle type
     * @return the calculated pricing multiplier
     */
    @Cacheable(value = "pricingMultipliers", key = "#tollZoneId + '_' + #vehicleType")
    public PricingMultiplier calculatePricingMultiplier(UUID tollZoneId, VehicleType vehicleType) {
        log.debug("Calculating pricing multiplier for zone {} and vehicle type {}", tollZoneId, vehicleType);
        
        LocalDateTime currentTime = LocalDateTime.now();
        
        // Get base multiplier (always 1.0 to start)
        BigDecimal baseMultiplier = BigDecimal.ONE;
        
        // Calculate traffic-based multiplier
        BigDecimal trafficMultiplier = calculateTrafficBasedMultiplier(tollZoneId);
        
        // Calculate time-based multiplier
        BigDecimal timeMultiplier = calculateTimeBasedMultiplier(tollZoneId, currentTime);
        
        // Calculate weather-based multiplier
        BigDecimal weatherMultiplier = calculateWeatherBasedMultiplier(tollZoneId);
        
        // Calculate event-based multiplier
        BigDecimal eventMultiplier = calculateEventBasedMultiplier(tollZoneId, currentTime);
        
        // Combine all multipliers
        BigDecimal finalMultiplier = baseMultiplier
                .multiply(trafficMultiplier)
                .multiply(timeMultiplier)
                .multiply(weatherMultiplier)
                .multiply(eventMultiplier)
                .setScale(3, RoundingMode.HALF_UP);
        
        // Ensure multiplier is within reasonable bounds (0.5 to 3.0)
        finalMultiplier = enforceMultiplierBounds(finalMultiplier);
        
        PricingMultiplier result = PricingMultiplier.builder()
                .tollZoneId(tollZoneId)
                .vehicleType(vehicleType)
                .baseMultiplier(baseMultiplier)
                .trafficMultiplier(trafficMultiplier)
                .timeMultiplier(timeMultiplier)
                .weatherMultiplier(weatherMultiplier)
                .eventMultiplier(eventMultiplier)
                .finalMultiplier(finalMultiplier)
                .calculatedAt(currentTime)
                .build();
        
        log.debug("Calculated pricing multiplier: {} for zone {}", finalMultiplier, tollZoneId);
        return result;
    }

    /**
     * Calculate traffic-based pricing multiplier
     * Requirements: 3.1 - Traffic density exceeds 80% capacity increases rates by up to 50%
     * Requirements: 3.1 - Traffic density below 30% capacity applies reduced rates
     */
    public BigDecimal calculateTrafficBasedMultiplier(UUID tollZoneId) {
        TrafficData trafficData = getTrafficData(tollZoneId);
        
        if (trafficData == null || !trafficData.isValid()) {
            log.debug("No valid traffic data for zone {}, using base multiplier", tollZoneId);
            return BigDecimal.ONE;
        }
        
        int trafficDensity = trafficData.getDensityPercentage();
        
        if (trafficDensity >= HIGH_TRAFFIC_THRESHOLD) {
            // High traffic: increase rates by up to 50%
            double multiplierValue = 1.0 + (0.5 * (trafficDensity - HIGH_TRAFFIC_THRESHOLD) / (100 - HIGH_TRAFFIC_THRESHOLD));
            BigDecimal multiplier = BigDecimal.valueOf(multiplierValue).setScale(3, RoundingMode.HALF_UP);
            
            // Cap at maximum multiplier
            if (multiplier.compareTo(MAX_TRAFFIC_MULTIPLIER) > 0) {
                multiplier = MAX_TRAFFIC_MULTIPLIER;
            }
            
            log.debug("High traffic density {}% in zone {}, applying multiplier {}", 
                    trafficDensity, tollZoneId, multiplier);
            return multiplier;
            
        } else if (trafficDensity <= LOW_TRAFFIC_THRESHOLD) {
            // Low traffic: reduce rates to encourage usage
            double multiplierValue = MIN_TRAFFIC_MULTIPLIER.doubleValue() + 
                    (0.2 * trafficDensity / LOW_TRAFFIC_THRESHOLD);
            BigDecimal multiplier = BigDecimal.valueOf(multiplierValue).setScale(3, RoundingMode.HALF_UP);
            
            log.debug("Low traffic density {}% in zone {}, applying multiplier {}", 
                    trafficDensity, tollZoneId, multiplier);
            return multiplier;
        }
        
        // Normal traffic: no adjustment
        return BigDecimal.ONE;
    }

    /**
     * Calculate time-based pricing multiplier
     * Requirements: 3.2 - Peak hours (7-9 AM, 6-8 PM) apply surge pricing multipliers
     */
    public BigDecimal calculateTimeBasedMultiplier(UUID tollZoneId, LocalDateTime dateTime) {
        LocalTime time = dateTime.toLocalTime();
        DayOfWeek dayOfWeek = dateTime.getDayOfWeek();
        
        // Get applicable time-based pricing rules
        List<PricingRule> timeBasedRules = pricingRuleRepository
                .findByTollZoneIdAndPricingTypeAndIsActiveTrue(tollZoneId, PricingType.TIME_BASED);
        
        // Add global time-based rules (null toll zone ID)
        timeBasedRules.addAll(pricingRuleRepository
                .findByTollZoneIdIsNullAndPricingTypeAndIsActiveTrue(PricingType.TIME_BASED));
        
        // Filter rules that apply to current time
        Optional<PricingRule> applicableRule = timeBasedRules.stream()
                .filter(rule -> rule.appliesToCurrentTime())
                .filter(rule -> rule.getApplicableDays().isEmpty() || rule.getApplicableDays().contains(dayOfWeek))
                .max(Comparator.comparing(PricingRule::getPriority));
        
        if (applicableRule.isPresent()) {
            PricingRule rule = applicableRule.get();
            log.debug("Applied time-based rule '{}' with multiplier {} for zone {} at {}", 
                    rule.getRuleName(), rule.getMultiplier(), tollZoneId, time);
            return rule.getMultiplier();
        }
        
        // Check for default peak hours if no specific rules exist
        if (isPeakHour(time, dayOfWeek)) {
            BigDecimal peakMultiplier = BigDecimal.valueOf(1.3); // 30% increase during peak hours
            log.debug("Peak hour detected at {}, applying default multiplier {} for zone {}", 
                    time, peakMultiplier, tollZoneId);
            return peakMultiplier;
        }
        
        return BigDecimal.ONE;
    }

    /**
     * Calculate weather-based pricing multiplier
     * Requirements: 3.3 - Adverse weather conditions reduce toll rates by 20%
     */
    public BigDecimal calculateWeatherBasedMultiplier(UUID tollZoneId) {
        WeatherData weatherData = getWeatherData(tollZoneId);
        
        if (weatherData == null || !weatherData.isValid()) {
            log.debug("No valid weather data for zone {}, using base multiplier", tollZoneId);
            return BigDecimal.ONE;
        }
        
        // Get weather-based pricing rules
        List<PricingRule> weatherRules = pricingRuleRepository
                .findByTollZoneIdAndPricingTypeAndIsActiveTrue(tollZoneId, PricingType.WEATHER_BASED);
        
        // Add global weather rules
        weatherRules.addAll(pricingRuleRepository
                .findByTollZoneIdIsNullAndPricingTypeAndIsActiveTrue(PricingType.WEATHER_BASED));
        
        // Find applicable weather rule
        Optional<PricingRule> applicableRule = weatherRules.stream()
                .filter(rule -> rule.appliesToWeather(weatherData.getCondition()))
                .max(Comparator.comparing(PricingRule::getPriority));
        
        if (applicableRule.isPresent()) {
            PricingRule rule = applicableRule.get();
            log.debug("Applied weather-based rule '{}' with multiplier {} for zone {} (weather: {})", 
                    rule.getRuleName(), rule.getMultiplier(), tollZoneId, weatherData.getCondition());
            return rule.getMultiplier();
        }
        
        // Default weather-based adjustments
        if (weatherData.isAdverse()) {
            log.debug("Adverse weather '{}' detected for zone {}, applying reduction multiplier {}", 
                    weatherData.getCondition(), tollZoneId, WEATHER_REDUCTION_MULTIPLIER);
            return WEATHER_REDUCTION_MULTIPLIER;
        }
        
        return BigDecimal.ONE;
    }

    /**
     * Calculate event-based pricing multiplier
     * Requirements: 3.4 - Special events and holidays can affect pricing
     */
    public BigDecimal calculateEventBasedMultiplier(UUID tollZoneId, LocalDateTime dateTime) {
        // Get event-based pricing rules
        List<PricingRule> eventRules = pricingRuleRepository
                .findByTollZoneIdAndPricingTypeAndIsActiveTrue(tollZoneId, PricingType.EVENT_BASED);
        
        // Add global event rules
        eventRules.addAll(pricingRuleRepository
                .findByTollZoneIdIsNullAndPricingTypeAndIsActiveTrue(PricingType.EVENT_BASED));
        
        // Filter rules that are currently effective
        Optional<PricingRule> applicableRule = eventRules.stream()
                .filter(PricingRule::isCurrentlyEffective)
                .filter(rule -> isEventRuleApplicable(rule, dateTime))
                .max(Comparator.comparing(PricingRule::getPriority));
        
        if (applicableRule.isPresent()) {
            PricingRule rule = applicableRule.get();
            log.debug("Applied event-based rule '{}' with multiplier {} for zone {}", 
                    rule.getRuleName(), rule.getMultiplier(), tollZoneId);
            return rule.getMultiplier();
        }
        
        return BigDecimal.ONE;
    }

    /**
     * Update traffic density for a toll zone
     * @param tollZoneId the toll zone ID
     * @param vehicleCount current number of vehicles
     * @param capacity maximum capacity of the zone
     */
    @Transactional
    public void updateTrafficDensity(UUID tollZoneId, int vehicleCount, int capacity) {
        if (capacity <= 0) {
            log.warn("Invalid capacity {} for toll zone {}", capacity, tollZoneId);
            return;
        }
        
        int densityPercentage = Math.min(100, (vehicleCount * 100) / capacity);
        
        TrafficData trafficData = TrafficData.builder()
                .tollZoneId(tollZoneId)
                .vehicleCount(vehicleCount)
                .capacity(capacity)
                .densityPercentage(densityPercentage)
                .lastUpdated(LocalDateTime.now())
                .build();
        
        trafficDensityCache.put(tollZoneId, trafficData);
        
        log.debug("Updated traffic density for zone {}: {} vehicles / {} capacity = {}%", 
                tollZoneId, vehicleCount, capacity, densityPercentage);
        
        // Clear pricing multiplier cache for this zone
        clearPricingCache(tollZoneId);
    }

    /**
     * Update weather data for a toll zone
     * @param tollZoneId the toll zone ID
     * @param condition weather condition
     * @param temperature temperature in Celsius
     * @param visibility visibility in kilometers
     */
    @Transactional
    public void updateWeatherData(UUID tollZoneId, String condition, double temperature, double visibility) {
        WeatherData weatherData = WeatherData.builder()
                .tollZoneId(tollZoneId)
                .condition(condition.toLowerCase())
                .temperature(temperature)
                .visibility(visibility)
                .lastUpdated(LocalDateTime.now())
                .build();
        
        weatherDataCache.put(tollZoneId, weatherData);
        
        log.debug("Updated weather data for zone {}: {} ({}°C, {}km visibility)", 
                tollZoneId, condition, temperature, visibility);
        
        // Clear pricing multiplier cache for this zone
        clearPricingCache(tollZoneId);
    }

    /**
     * Apply weather adjustment to base price
     * @param basePrice the base price
     * @param weatherCondition the current weather condition
     * @return adjusted price
     */
    public BigDecimal applyWeatherAdjustment(BigDecimal basePrice, String weatherCondition) {
        if (basePrice == null || weatherCondition == null) {
            return basePrice;
        }
        
        BigDecimal weatherMultiplier = calculateWeatherMultiplierForCondition(weatherCondition);
        return basePrice.multiply(weatherMultiplier).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Get current traffic density for a toll zone
     * @param tollZoneId the toll zone ID
     * @return traffic density percentage (0-100)
     */
    public int getCurrentTrafficDensity(UUID tollZoneId) {
        TrafficData trafficData = getTrafficData(tollZoneId);
        return trafficData != null ? trafficData.getDensityPercentage() : 0;
    }

    /**
     * Get current weather condition for a toll zone
     * @param tollZoneId the toll zone ID
     * @return weather condition string
     */
    public String getCurrentWeatherCondition(UUID tollZoneId) {
        WeatherData weatherData = getWeatherData(tollZoneId);
        return weatherData != null ? weatherData.getCondition() : "unknown";
    }

    /**
     * Check if current time is peak hour
     */
    private boolean isPeakHour(LocalTime time, DayOfWeek dayOfWeek) {
        // Only apply peak hours on weekdays
        if (dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY) {
            return false;
        }
        
        // Morning peak: 7:00 AM - 9:00 AM
        if (!time.isBefore(LocalTime.of(7, 0)) && !time.isAfter(LocalTime.of(9, 0))) {
            return true;
        }
        
        // Evening peak: 6:00 PM - 8:00 PM
        if (!time.isBefore(LocalTime.of(18, 0)) && !time.isAfter(LocalTime.of(20, 0))) {
            return true;
        }
        
        return false;
    }

    /**
     * Check if an event rule is applicable to the current date/time
     */
    private boolean isEventRuleApplicable(PricingRule rule, LocalDateTime dateTime) {
        // Check if rule has specific date/time conditions in the condition expression
        String condition = rule.getConditionExpression();
        if (condition == null || condition.trim().isEmpty()) {
            return true; // No specific conditions, rule applies
        }
        
        // Simple condition parsing (in a real implementation, use a proper expression evaluator)
        if (condition.contains("holiday")) {
            return isHoliday(dateTime.toLocalDate());
        }
        
        if (condition.contains("weekend")) {
            DayOfWeek dayOfWeek = dateTime.getDayOfWeek();
            return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
        }
        
        return true;
    }

    /**
     * Simple holiday check (in a real implementation, integrate with holiday API)
     */
    private boolean isHoliday(java.time.LocalDate date) {
        // Simplified holiday detection - in practice, integrate with holiday service
        int month = date.getMonthValue();
        int day = date.getDayOfMonth();
        
        // Some major Indian holidays (simplified)
        return (month == 1 && day == 26) || // Republic Day
               (month == 8 && day == 15) || // Independence Day
               (month == 10 && day == 2);   // Gandhi Jayanti
    }

    /**
     * Calculate weather multiplier for a specific condition
     */
    private BigDecimal calculateWeatherMultiplierForCondition(String condition) {
        String lowerCondition = condition.toLowerCase();
        
        if (lowerCondition.contains("rain") || lowerCondition.contains("storm") || 
            lowerCondition.contains("fog") || lowerCondition.contains("snow")) {
            return WEATHER_REDUCTION_MULTIPLIER; // 20% reduction
        }
        
        return BigDecimal.ONE; // No adjustment for clear weather
    }

    /**
     * Get traffic data from cache
     */
    private TrafficData getTrafficData(UUID tollZoneId) {
        TrafficData data = trafficDensityCache.get(tollZoneId);
        
        // Check if data is stale (older than 5 minutes)
        if (data != null && data.getLastUpdated().isBefore(LocalDateTime.now().minusMinutes(5))) {
            log.debug("Traffic data for zone {} is stale, removing from cache", tollZoneId);
            trafficDensityCache.remove(tollZoneId);
            return null;
        }
        
        return data;
    }

    /**
     * Get weather data from cache
     */
    private WeatherData getWeatherData(UUID tollZoneId) {
        WeatherData data = weatherDataCache.get(tollZoneId);
        
        // Check if data is stale (older than 30 minutes)
        if (data != null && data.getLastUpdated().isBefore(LocalDateTime.now().minusMinutes(30))) {
            log.debug("Weather data for zone {} is stale, removing from cache", tollZoneId);
            weatherDataCache.remove(tollZoneId);
            return null;
        }
        
        return data;
    }

    /**
     * Enforce multiplier bounds to prevent extreme pricing
     */
    private BigDecimal enforceMultiplierBounds(BigDecimal multiplier) {
        BigDecimal minMultiplier = BigDecimal.valueOf(0.5); // Maximum 50% discount
        BigDecimal maxMultiplier = BigDecimal.valueOf(3.0); // Maximum 200% increase
        
        if (multiplier.compareTo(minMultiplier) < 0) {
            log.warn("Multiplier {} below minimum {}, capping to minimum", multiplier, minMultiplier);
            return minMultiplier;
        }
        
        if (multiplier.compareTo(maxMultiplier) > 0) {
            log.warn("Multiplier {} above maximum {}, capping to maximum", multiplier, maxMultiplier);
            return maxMultiplier;
        }
        
        return multiplier;
    }

    /**
     * Clear pricing cache for a specific toll zone
     */
    private void clearPricingCache(UUID tollZoneId) {
        // In a real implementation with Redis, clear cache entries for this zone
        log.debug("Clearing pricing cache for zone {}", tollZoneId);
    }

    /**
     * Get pricing summary for a toll zone
     * @param tollZoneId the toll zone ID
     * @return pricing summary
     */
    public PricingSummary getPricingSummary(UUID tollZoneId) {
        TrafficData trafficData = getTrafficData(tollZoneId);
        WeatherData weatherData = getWeatherData(tollZoneId);
        PricingMultiplier multiplier = calculatePricingMultiplier(tollZoneId, VehicleType.CAR);
        
        return PricingSummary.builder()
                .tollZoneId(tollZoneId)
                .currentTrafficDensity(trafficData != null ? trafficData.getDensityPercentage() : 0)
                .currentWeatherCondition(weatherData != null ? weatherData.getCondition() : "unknown")
                .currentMultiplier(multiplier.getFinalMultiplier())
                .isPeakHour(isPeakHour(LocalTime.now(), LocalDateTime.now().getDayOfWeek()))
                .lastUpdated(LocalDateTime.now())
                .build();
    }

    // Inner classes for data structures

    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class PricingMultiplier {
        private UUID tollZoneId;
        private VehicleType vehicleType;
        private BigDecimal baseMultiplier;
        private BigDecimal trafficMultiplier;
        private BigDecimal timeMultiplier;
        private BigDecimal weatherMultiplier;
        private BigDecimal eventMultiplier;
        private BigDecimal finalMultiplier;
        private LocalDateTime calculatedAt;
    }

    @lombok.Data
    @lombok.Builder
    public static class TrafficData {
        private UUID tollZoneId;
        private int vehicleCount;
        private int capacity;
        private int densityPercentage;
        private LocalDateTime lastUpdated;
        
        public boolean isValid() {
            return lastUpdated != null && 
                   lastUpdated.isAfter(LocalDateTime.now().minusMinutes(10)) &&
                   capacity > 0;
        }
    }

    @lombok.Data
    @lombok.Builder
    public static class WeatherData {
        private UUID tollZoneId;
        private String condition;
        private double temperature;
        private double visibility;
        private LocalDateTime lastUpdated;
        
        public boolean isValid() {
            return lastUpdated != null && 
                   lastUpdated.isAfter(LocalDateTime.now().minusHours(1)) &&
                   condition != null && !condition.trim().isEmpty();
        }
        
        public boolean isAdverse() {
            if (condition == null) return false;
            String lower = condition.toLowerCase();
            return lower.contains("rain") || lower.contains("storm") || 
                   lower.contains("fog") || lower.contains("snow") ||
                   visibility < 1.0; // Less than 1km visibility
        }
    }

    @lombok.Data
    @lombok.Builder
    public static class PricingSummary {
        private UUID tollZoneId;
        private int currentTrafficDensity;
        private String currentWeatherCondition;
        private BigDecimal currentMultiplier;
        private boolean isPeakHour;
        private LocalDateTime lastUpdated;
    }
}
