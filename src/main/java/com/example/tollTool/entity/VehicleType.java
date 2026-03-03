package com.example.tollTool.entity;

/**
 * Enumeration representing different types of vehicles in the toll system.
 * Maps to the vehicle_type enum in the database.
 */
public enum VehicleType {
    CAR("Car", 1.0),
    TRUCK("Truck", 2.5),
    BUS("Bus", 2.0),
    MOTORCYCLE("Motorcycle", 0.5),
    TRAILER("Trailer", 3.0);

    private final String displayName;
    private final double tollMultiplier;

    VehicleType(String displayName, double tollMultiplier) {
        this.displayName = displayName;
        this.tollMultiplier = tollMultiplier;
    }

    public String getDisplayName() {
        return displayName;
    }

    public double getTollMultiplier() {
        return tollMultiplier;
    }

    /**
     * Get vehicle type from string value (case-insensitive)
     */
    public static VehicleType fromString(String type) {
        if (type == null) {
            return null;
        }
        try {
            return VehicleType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Check if this vehicle type requires special handling
     */
    public boolean isCommercialVehicle() {
        return this == TRUCK || this == BUS || this == TRAILER;
    }

    /**
     * Check if this vehicle type has reduced toll rates
     */
    public boolean hasReducedRate() {
        return this == MOTORCYCLE;
    }
}