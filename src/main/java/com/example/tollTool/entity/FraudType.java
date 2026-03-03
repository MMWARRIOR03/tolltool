package com.example.tollTool.entity;

/**
 * Enumeration of fraud types detected in the toll system
 */
public enum FraudType {
    PAYMENT_FRAUD("Payment fraud detected"),
    IDENTITY_FRAUD("Identity fraud detected"),
    DEVICE_TAMPERING("Device tampering detected"),
    LOCATION_SPOOFING("GPS location spoofing"),
    GPS_SPOOFING("GPS location spoofing"),
    DUPLICATE_TRANSACTION("Duplicate transaction fraud"),
    ACCOUNT_TAKEOVER("Account takeover attempt"),
    FAKE_REGISTRATION("Fake vehicle registration"),
    SYSTEM_MANIPULATION("System manipulation attempt"),
    SPEED_ANOMALY("Abnormal speed detected"),
    TELEPORTATION("Impossible location jump detected"),
    COORDINATE_DUPLICATION("Duplicate coordinates detected"),
    INVALID_COORDINATES("Invalid GPS coordinates"),
    REPORTING_ANOMALY("Reporting frequency anomaly");

    private final String description;

    FraudType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}