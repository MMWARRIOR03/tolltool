package com.example.tollTool.entity;

/**
 * Enumeration of pricing types for toll calculation
 */
public enum PricingType {
    FLAT_RATE("Flat Rate"),
    DISTANCE_BASED("Distance Based"),
    TIME_BASED("Time Based"),
    TRAFFIC_BASED("Legacy Traffic Based"),
    VEHICLE_TYPE_BASED("Vehicle Type Based"),
    DYNAMIC("Dynamic Pricing"),
    CONGESTION_BASED("Congestion Based"),
    PEAK_HOURS("Peak Hours"),
    OFF_PEAK("Off Peak"),
    WEATHER_BASED("Weather Based"),
    EVENT_BASED("Event Based");

    private final String description;

    PricingType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public String getDisplayName() {
        return description;
    }
}
