package com.example.tollTool.entity;

/**
 * Enumeration representing the status of a route segment in the toll system.
 * Used to track the lifecycle of a vehicle's journey through a toll zone.
 */
public enum SegmentStatus {
    ACTIVE("Active", "Vehicle is currently traveling through the toll zone"),
    COMPLETED("Completed", "Vehicle has successfully exited the toll zone"),
    CANCELLED("Cancelled", "Route segment was cancelled due to system issues"),
    ERROR("Error", "Route segment has data errors or processing issues"),
    PENDING_VALIDATION("Pending Validation", "Route segment is awaiting validation"),
    FRAUD_SUSPECTED("Fraud Suspected", "Route segment has been flagged for potential fraud"),
    VALIDATED("Validated", "Route segment has been validated and approved"),
    DISPUTED("Disputed", "Route segment is under dispute by the vehicle owner");

    private final String displayName;
    private final String description;

    SegmentStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    /**
     * Get the display name of the segment status
     * @return display name
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Get the description of the segment status
     * @return description
     */
    public String getDescription() {
        return description;
    }

    /**
     * Check if the segment is in a final state (no further processing expected)
     * @return true if the segment is in a final state
     */
    public boolean isFinalState() {
        return this == COMPLETED || this == CANCELLED || this == VALIDATED;
    }

    /**
     * Check if the segment is in an error state
     * @return true if the segment has errors
     */
    public boolean isErrorState() {
        return this == ERROR || this == FRAUD_SUSPECTED;
    }

    /**
     * Check if the segment is currently being processed
     * @return true if the segment is being processed
     */
    public boolean isProcessing() {
        return this == ACTIVE || this == PENDING_VALIDATION;
    }

    /**
     * Check if the segment can be used for toll calculation
     * @return true if the segment is valid for toll calculation
     */
    public boolean isValidForTollCalculation() {
        return this == COMPLETED || this == VALIDATED;
    }

    /**
     * Check if the segment requires manual review
     * @return true if manual review is required
     */
    public boolean requiresManualReview() {
        return this == FRAUD_SUSPECTED || this == DISPUTED || this == ERROR;
    }

    /**
     * Get the next possible statuses from the current status
     * @return array of possible next statuses
     */
    public SegmentStatus[] getNextPossibleStatuses() {
        return switch (this) {
            case ACTIVE -> new SegmentStatus[]{COMPLETED, CANCELLED, ERROR, FRAUD_SUSPECTED};
            case COMPLETED -> new SegmentStatus[]{VALIDATED, DISPUTED, FRAUD_SUSPECTED};
            case PENDING_VALIDATION -> new SegmentStatus[]{VALIDATED, ERROR, FRAUD_SUSPECTED};
            case FRAUD_SUSPECTED -> new SegmentStatus[]{VALIDATED, ERROR, CANCELLED};
            case DISPUTED -> new SegmentStatus[]{VALIDATED, ERROR, CANCELLED};
            case ERROR -> new SegmentStatus[]{PENDING_VALIDATION, CANCELLED};
            case CANCELLED, VALIDATED -> new SegmentStatus[]{}; // Final states
        };
    }

    /**
     * Check if transition to another status is allowed
     * @param targetStatus the target status to transition to
     * @return true if transition is allowed
     */
    public boolean canTransitionTo(SegmentStatus targetStatus) {
        SegmentStatus[] allowedStatuses = getNextPossibleStatuses();
        for (SegmentStatus status : allowedStatuses) {
            if (status == targetStatus) {
                return true;
            }
        }
        return false;
    }

    /**
     * Get the priority level for processing (higher number = higher priority)
     * @return priority level (1-10)
     */
    public int getProcessingPriority() {
        return switch (this) {
            case FRAUD_SUSPECTED -> 10;
            case ERROR -> 9;
            case DISPUTED -> 8;
            case PENDING_VALIDATION -> 7;
            case ACTIVE -> 6;
            case COMPLETED -> 5;
            case VALIDATED -> 3;
            case CANCELLED -> 1;
        };
    }

    /**
     * Check if the segment status indicates a successful journey
     * @return true if the journey was successful
     */
    public boolean isSuccessfulJourney() {
        return this == COMPLETED || this == VALIDATED;
    }

    @Override
    public String toString() {
        return displayName;
    }
}