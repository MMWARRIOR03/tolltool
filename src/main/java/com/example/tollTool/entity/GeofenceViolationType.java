package com.example.tollTool.entity;

/**
 * Enumeration of different types of geofence violations.
 */
public enum GeofenceViolationType {
    /**
     * Vehicle entered a restricted area (military base, airport, etc.)
     */
    RESTRICTED_AREA_ENTRY,
    
    /**
     * GPS coordinates are not near any known road network
     */
    OFF_ROAD_COORDINATES,
    
    /**
     * GPS coordinates are outside valid geographical bounds
     */
    INVALID_COORDINATES,
    
    /**
     * GPS coordinates show impossible precision (potential spoofing)
     */
    SUSPICIOUS_PRECISION,
    
    /**
     * Vehicle coordinates indicate teleportation
     */
    TELEPORTATION_DETECTED,
    
    /**
     * Multiple vehicles reporting identical coordinates
     */
    COORDINATE_DUPLICATION,
    
    /**
     * Vehicle in unauthorized toll zone
     */
    UNAUTHORIZED_ZONE_ACCESS,
    
    /**
     * GPS signal manipulation detected
     */
    GPS_MANIPULATION
}