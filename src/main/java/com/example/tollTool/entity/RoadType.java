package com.example.tollTool.entity;

/**
 * Enumeration representing different types of roads in the toll system.
 * Used to categorize toll zones and apply appropriate pricing strategies.
 */
public enum RoadType {
    HIGHWAY("Highway", "Major highways and expressways"),
    EXPRESSWAY("Expressway", "High-speed expressways with controlled access"),
    NATIONAL_HIGHWAY("National Highway", "National highways connecting major cities"),
    STATE_HIGHWAY("State Highway", "State highways within state boundaries"),
    ARTERIAL_ROAD("Arterial Road", "Major arterial roads in urban areas"),
    COLLECTOR_ROAD("Collector Road", "Collector roads connecting local areas"),
    BRIDGE("Bridge", "Bridge toll zones"),
    TUNNEL("Tunnel", "Tunnel toll zones"),
    URBAN_TOLL_ROAD("Urban Toll Road", "Toll roads within urban areas"),
    BYPASS("Bypass", "Bypass roads around cities");

    private final String displayName;
    private final String description;

    RoadType(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    /**
     * Get the display name of the road type
     * @return display name
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Get the description of the road type
     * @return description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Get the default speed limit for this road type
     * @return default speed limit in km/h
     */
    public int getDefaultSpeedLimit() {
        return switch (this) {
            case EXPRESSWAY -> 120;
            case HIGHWAY, NATIONAL_HIGHWAY -> 100;
            case STATE_HIGHWAY -> 80;
            case BYPASS -> 80;
            case ARTERIAL_ROAD -> 60;
            case COLLECTOR_ROAD -> 50;
            case URBAN_TOLL_ROAD -> 50;
            case BRIDGE, TUNNEL -> 60;
        };
    }

    /**
     * Get the priority level for this road type (higher number = higher priority)
     * @return priority level (1-10)
     */
    public int getPriorityLevel() {
        return switch (this) {
            case EXPRESSWAY -> 10;
            case HIGHWAY -> 9;
            case NATIONAL_HIGHWAY -> 8;
            case STATE_HIGHWAY -> 7;
            case BYPASS -> 6;
            case BRIDGE, TUNNEL -> 6;
            case ARTERIAL_ROAD -> 5;
            case COLLECTOR_ROAD -> 4;
            case URBAN_TOLL_ROAD -> 3;
        };
    }

    /**
     * Check if this road type typically has higher toll rates
     * @return true if this is a premium road type
     */
    public boolean isPremiumRoadType() {
        return this == EXPRESSWAY || this == HIGHWAY || this == NATIONAL_HIGHWAY;
    }

    /**
     * Check if this road type is typically found in urban areas
     * @return true if this is an urban road type
     */
    public boolean isUrbanRoadType() {
        return this == URBAN_TOLL_ROAD || this == ARTERIAL_ROAD || this == COLLECTOR_ROAD;
    }

    /**
     * Get the base rate multiplier for this road type
     * @return multiplier to apply to base toll rates
     */
    public double getBaseRateMultiplier() {
        return switch (this) {
            case EXPRESSWAY -> 1.5;
            case HIGHWAY -> 1.3;
            case NATIONAL_HIGHWAY -> 1.2;
            case STATE_HIGHWAY -> 1.0;
            case BRIDGE, TUNNEL -> 1.4;
            case BYPASS -> 1.1;
            case ARTERIAL_ROAD -> 0.9;
            case COLLECTOR_ROAD -> 0.8;
            case URBAN_TOLL_ROAD -> 0.7;
        };
    }

    @Override
    public String toString() {
        return displayName;
    }
}