package com.example.tollTool.entity;

/**
 * Enumeration of vehicle statuses in the toll system
 */
public enum VehicleStatus {
    ACTIVE("Active"),
    INACTIVE("Inactive"),
    SUSPENDED("Suspended"),
    BLACKLISTED("Blacklisted"),
    PENDING_VERIFICATION("Pending Verification"),
    EXPIRED_REGISTRATION("Expired Registration");

    private final String description;

    VehicleStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}