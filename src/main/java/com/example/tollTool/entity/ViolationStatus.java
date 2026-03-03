package com.example.tollTool.entity;

/**
 * Enumeration of violation status values.
 */
public enum ViolationStatus {
    /**
     * Violation detected and pending review
     */
    PENDING,
    
    /**
     * Violation confirmed and penalty applied
     */
    PENALTY_APPLIED,
    
    /**
     * Violation resolved after investigation
     */
    RESOLVED,
    
    /**
     * Violation dismissed as false positive
     */
    DISMISSED,
    
    /**
     * Violation under investigation
     */
    UNDER_INVESTIGATION
}