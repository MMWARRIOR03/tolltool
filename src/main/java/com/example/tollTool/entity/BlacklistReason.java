package com.example.tollTool.entity;

/**
 * Enumeration of reasons why a vehicle might be blacklisted
 */
public enum BlacklistReason {
    FRAUD_DETECTED("Fraudulent activity detected"),
    PAYMENT_FAILURE("Repeated payment failures"),
    STOLEN_VEHICLE("Vehicle reported as stolen"),
    INVALID_REGISTRATION("Invalid or expired registration"),
    COURT_ORDER("Court order or legal restriction"),
    ADMINISTRATIVE("Administrative decision"),
    SYSTEM_ABUSE("System abuse or manipulation"),
    REPEATED_VIOLATIONS("Repeated traffic violations"),
    DEVICE_TAMPERING("Device tampering detected");

    private final String description;

    BlacklistReason(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}