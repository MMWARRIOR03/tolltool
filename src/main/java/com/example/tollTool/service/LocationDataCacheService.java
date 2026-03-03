package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollZone;
import com.example.tollTool.repository.TollZoneRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Point;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Service for caching GPS location data and toll zones in Redis
 * to improve performance of frequently accessed data.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LocationDataCacheService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final TollZoneRepository tollZoneRepository;
    private final ObjectMapper objectMapper;

    // Cache key prefixes
    private static final String TOLL_ZONE_PREFIX = "toll_zone:";
    private static final String VEHICLE_LOCATION_PREFIX = "vehicle_location:";
    private static final String ZONE_LOOKUP_PREFIX = "zone_lookup:";
    private static final String ACTIVE_ZONES_KEY = "active_toll_zones";
    private static final String VEHICLE_CURRENT_ZONE_PREFIX = "vehicle_current_zone:";
    private static final String LOCATION_HISTORY_PREFIX = "location_history:";

    // Cache TTL settings
    private static final Duration TOLL_ZONE_TTL = Duration.ofHours(24);
    private static final Duration VEHICLE_LOCATION_TTL = Duration.ofMinutes(30);
    private static final Duration ZONE_LOOKUP_TTL = Duration.ofHours(6);
    private static final Duration ACTIVE_ZONES_TTL = Duration.ofHours(12);
    private static final Duration CURRENT_ZONE_TTL = Duration.ofMinutes(15);
    private static final Duration LOCATION_HISTORY_TTL = Duration.ofHours(2);

    /**
     * Cache a toll zone for fast lookup
     * @param tollZone the toll zone to cache
     */
    public void cacheTollZone(TollZone tollZone) {
        if (tollZone == null || tollZone.getZoneId() == null) {
            return;
        }

        try {
            String key = TOLL_ZONE_PREFIX + tollZone.getZoneId().toString();
            
            // Create a simplified version for caching (without complex geometry)
            TollZoneCacheData cacheData = TollZoneCacheData.fromTollZone(tollZone);
            
            redisTemplate.opsForValue().set(key, cacheData, TOLL_ZONE_TTL);
            log.debug("Cached toll zone: {} with key: {}", tollZone.getZoneName(), key);
            
        } catch (Exception e) {
            log.error("Error caching toll zone: {}", tollZone.getZoneId(), e);
        }
    }

    /**
     * Get toll zone from cache
     * @param zoneId the zone ID
     * @return cached toll zone data or null if not found
     */
    public TollZoneCacheData getCachedTollZone(UUID zoneId) {
        if (zoneId == null) {
            return null;
        }

        try {
            String key = TOLL_ZONE_PREFIX + zoneId.toString();
            Object cached = redisTemplate.opsForValue().get(key);
            
            if (cached instanceof TollZoneCacheData) {
                log.debug("Retrieved toll zone from cache: {}", zoneId);
                return (TollZoneCacheData) cached;
            }
            
        } catch (Exception e) {
            log.error("Error retrieving toll zone from cache: {}", zoneId, e);
        }
        
        return null;
    }

    /**
     * Cache the latest location data for a vehicle
     * @param vehicleId the vehicle ID
     * @param locationData the location data to cache
     */
    public void cacheLatestLocationForVehicle(String vehicleId, LocationData locationData) {
        if (vehicleId == null || locationData == null) {
            return;
        }

        try {
            String key = VEHICLE_LOCATION_PREFIX + vehicleId;
            
            VehicleLocationCacheData cacheData = VehicleLocationCacheData.fromLocationData(locationData);
            
            redisTemplate.opsForValue().set(key, cacheData, VEHICLE_LOCATION_TTL);
            log.debug("Cached latest location for vehicle: {}", vehicleId);
            
        } catch (Exception e) {
            log.error("Error caching location for vehicle: {}", vehicleId, e);
        }
    }

    /**
     * Get cached latest location for a vehicle
     * @param vehicleId the vehicle ID
     * @return cached location data or null if not found
     */
    public VehicleLocationCacheData getCachedLatestLocation(String vehicleId) {
        if (vehicleId == null) {
            return null;
        }

        try {
            String key = VEHICLE_LOCATION_PREFIX + vehicleId;
            Object cached = redisTemplate.opsForValue().get(key);
            
            if (cached instanceof VehicleLocationCacheData) {
                log.debug("Retrieved latest location from cache for vehicle: {}", vehicleId);
                return (VehicleLocationCacheData) cached;
            }
            
        } catch (Exception e) {
            log.error("Error retrieving cached location for vehicle: {}", vehicleId, e);
        }
        
        return null;
    }

    /**
     * Cache all active toll zones for fast lookup
     */
    public void cacheActiveTollZones() {
        try {
            List<TollZone> activeTollZones = tollZoneRepository.findByIsActiveTrue();
            
            List<TollZoneCacheData> cacheDataList = activeTollZones.stream()
                .map(TollZoneCacheData::fromTollZone)
                .collect(Collectors.toList());
            
            redisTemplate.opsForValue().set(ACTIVE_ZONES_KEY, cacheDataList, ACTIVE_ZONES_TTL);
            
            // Also cache individual zones
            activeTollZones.forEach(this::cacheTollZone);
            
            log.info("Cached {} active toll zones", activeTollZones.size());
            
        } catch (Exception e) {
            log.error("Error caching active toll zones", e);
        }
    }

    /**
     * Get all cached active toll zones
     * @return list of cached toll zone data
     */
    @SuppressWarnings("unchecked")
    public List<TollZoneCacheData> getCachedActiveTollZones() {
        try {
            Object cached = redisTemplate.opsForValue().get(ACTIVE_ZONES_KEY);
            
            if (cached instanceof List) {
                log.debug("Retrieved {} active toll zones from cache", ((List<?>) cached).size());
                return (List<TollZoneCacheData>) cached;
            }
            
        } catch (Exception e) {
            log.error("Error retrieving cached active toll zones", e);
        }
        
        return List.of();
    }

    /**
     * Cache the current toll zone for a vehicle
     * @param vehicleId the vehicle ID
     * @param zoneId the current zone ID (null if not in any zone)
     */
    public void cacheCurrentZoneForVehicle(String vehicleId, UUID zoneId) {
        if (vehicleId == null) {
            return;
        }

        try {
            String key = VEHICLE_CURRENT_ZONE_PREFIX + vehicleId;
            
            if (zoneId != null) {
                redisTemplate.opsForValue().set(key, zoneId.toString(), CURRENT_ZONE_TTL);
                log.debug("Cached current zone {} for vehicle: {}", zoneId, vehicleId);
            } else {
                redisTemplate.delete(key);
                log.debug("Cleared current zone cache for vehicle: {}", vehicleId);
            }
            
        } catch (Exception e) {
            log.error("Error caching current zone for vehicle: {}", vehicleId, e);
        }
    }

    /**
     * Get cached current zone for a vehicle
     * @param vehicleId the vehicle ID
     * @return zone ID or null if not cached or not in any zone
     */
    public UUID getCachedCurrentZone(String vehicleId) {
        if (vehicleId == null) {
            return null;
        }

        try {
            String key = VEHICLE_CURRENT_ZONE_PREFIX + vehicleId;
            Object cached = redisTemplate.opsForValue().get(key);
            
            if (cached instanceof String) {
                UUID zoneId = UUID.fromString((String) cached);
                log.debug("Retrieved current zone {} from cache for vehicle: {}", zoneId, vehicleId);
                return zoneId;
            }
            
        } catch (Exception e) {
            log.error("Error retrieving cached current zone for vehicle: {}", vehicleId, e);
        }
        
        return null;
    }

    /**
     * Get current zone name for a vehicle (for dashboard display)
     * @param vehicleId the vehicle ID
     * @return zone name or "Unknown" if not found
     */
    public String getCurrentZoneForVehicle(String vehicleId) {
        try {
            UUID zoneId = getCachedCurrentZone(vehicleId);
            if (zoneId != null) {
                TollZoneCacheData zoneData = getCachedTollZone(zoneId);
                if (zoneData != null) {
                    return zoneData.getZoneName();
                }
            }
            return "Unknown";
        } catch (Exception e) {
            log.error("Error getting current zone name for vehicle: {}", vehicleId, e);
            return "Unknown";
        }
    }

    /**
     * Cache recent location history for a vehicle
     * @param vehicleId the vehicle ID
     * @param locationHistory list of recent location data
     */
    public void cacheLocationHistory(String vehicleId, List<LocationData> locationHistory) {
        if (vehicleId == null || locationHistory == null || locationHistory.isEmpty()) {
            return;
        }

        try {
            String key = LOCATION_HISTORY_PREFIX + vehicleId;
            
            List<VehicleLocationCacheData> cacheDataList = locationHistory.stream()
                .map(VehicleLocationCacheData::fromLocationData)
                .collect(Collectors.toList());
            
            redisTemplate.opsForValue().set(key, cacheDataList, LOCATION_HISTORY_TTL);
            log.debug("Cached {} location history records for vehicle: {}", cacheDataList.size(), vehicleId);
            
        } catch (Exception e) {
            log.error("Error caching location history for vehicle: {}", vehicleId, e);
        }
    }

    /**
     * Get cached location history for a vehicle
     * @param vehicleId the vehicle ID
     * @return list of cached location data or empty list if not found
     */
    @SuppressWarnings("unchecked")
    public List<VehicleLocationCacheData> getCachedLocationHistory(String vehicleId) {
        if (vehicleId == null) {
            return List.of();
        }

        try {
            String key = LOCATION_HISTORY_PREFIX + vehicleId;
            Object cached = redisTemplate.opsForValue().get(key);
            
            if (cached instanceof List) {
                List<VehicleLocationCacheData> history = (List<VehicleLocationCacheData>) cached;
                log.debug("Retrieved {} location history records from cache for vehicle: {}", 
                    history.size(), vehicleId);
                return history;
            }
            
        } catch (Exception e) {
            log.error("Error retrieving cached location history for vehicle: {}", vehicleId, e);
        }
        
        return List.of();
    }

    /**
     * Cache zone lookup result for coordinates
     * @param latitude the latitude
     * @param longitude the longitude
     * @param zoneIds list of zone IDs containing the coordinates
     */
    public void cacheZoneLookup(double latitude, double longitude, List<UUID> zoneIds) {
        try {
            String key = ZONE_LOOKUP_PREFIX + formatCoordinateKey(latitude, longitude);
            
            List<String> zoneIdStrings = zoneIds.stream()
                .map(UUID::toString)
                .collect(Collectors.toList());
            
            redisTemplate.opsForValue().set(key, zoneIdStrings, ZONE_LOOKUP_TTL);
            log.debug("Cached zone lookup for coordinates ({}, {}): {} zones", 
                latitude, longitude, zoneIds.size());
            
        } catch (Exception e) {
            log.error("Error caching zone lookup for coordinates ({}, {})", latitude, longitude, e);
        }
    }

    /**
     * Get cached zone lookup result
     * @param latitude the latitude
     * @param longitude the longitude
     * @return list of zone IDs or null if not cached
     */
    @SuppressWarnings("unchecked")
    public List<UUID> getCachedZoneLookup(double latitude, double longitude) {
        try {
            String key = ZONE_LOOKUP_PREFIX + formatCoordinateKey(latitude, longitude);
            Object cached = redisTemplate.opsForValue().get(key);
            
            if (cached instanceof List) {
                List<String> zoneIdStrings = (List<String>) cached;
                List<UUID> zoneIds = zoneIdStrings.stream()
                    .map(UUID::fromString)
                    .collect(Collectors.toList());
                
                log.debug("Retrieved zone lookup from cache for coordinates ({}, {}): {} zones", 
                    latitude, longitude, zoneIds.size());
                return zoneIds;
            }
            
        } catch (Exception e) {
            log.error("Error retrieving cached zone lookup for coordinates ({}, {})", latitude, longitude, e);
        }
        
        return null;
    }

    /**
     * Clear all cached data for a vehicle
     * @param vehicleId the vehicle ID
     */
    public void clearVehicleCache(String vehicleId) {
        if (vehicleId == null) {
            return;
        }

        try {
            Set<String> keysToDelete = Set.of(
                VEHICLE_LOCATION_PREFIX + vehicleId,
                VEHICLE_CURRENT_ZONE_PREFIX + vehicleId,
                LOCATION_HISTORY_PREFIX + vehicleId
            );
            
            redisTemplate.delete(keysToDelete);
            log.info("Cleared cache for vehicle: {}", vehicleId);
            
        } catch (Exception e) {
            log.error("Error clearing cache for vehicle: {}", vehicleId, e);
        }
    }

    /**
     * Clear all toll zone caches
     */
    public void clearTollZoneCache() {
        try {
            Set<String> keys = redisTemplate.keys(TOLL_ZONE_PREFIX + "*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
            
            redisTemplate.delete(ACTIVE_ZONES_KEY);
            
            log.info("Cleared all toll zone caches");
            
        } catch (Exception e) {
            log.error("Error clearing toll zone cache", e);
        }
    }

    /**
     * Get cache statistics
     * @return map of cache statistics
     */
    public Map<String, Object> getCacheStatistics() {
        Map<String, Object> stats = new HashMap<>();
        
        try {
            // Count different types of cached data
            stats.put("tollZoneCount", countKeysWithPrefix(TOLL_ZONE_PREFIX));
            stats.put("vehicleLocationCount", countKeysWithPrefix(VEHICLE_LOCATION_PREFIX));
            stats.put("zoneLookupCount", countKeysWithPrefix(ZONE_LOOKUP_PREFIX));
            stats.put("currentZoneCount", countKeysWithPrefix(VEHICLE_CURRENT_ZONE_PREFIX));
            stats.put("locationHistoryCount", countKeysWithPrefix(LOCATION_HISTORY_PREFIX));
            
            // Check if active zones are cached
            stats.put("activeZonesCached", redisTemplate.hasKey(ACTIVE_ZONES_KEY));
            
            log.debug("Retrieved cache statistics: {}", stats);
            
        } catch (Exception e) {
            log.error("Error retrieving cache statistics", e);
            stats.put("error", e.getMessage());
        }
        
        return stats;
    }

    /**
     * Format coordinate key for caching (rounded to reduce cache size)
     */
    private String formatCoordinateKey(double latitude, double longitude) {
        // Round to 4 decimal places (~11m precision) to reduce cache keys
        return String.format("%.4f,%.4f", latitude, longitude);
    }

    /**
     * Count keys with a specific prefix
     */
    private long countKeysWithPrefix(String prefix) {
        try {
            Set<String> keys = redisTemplate.keys(prefix + "*");
            return keys != null ? keys.size() : 0;
        } catch (Exception e) {
            log.error("Error counting keys with prefix: {}", prefix, e);
            return 0;
        }
    }

    /**
     * Cache data class for toll zones
     */
    public static class TollZoneCacheData {
        private UUID zoneId;
        private String zoneName;
        private String zoneCode;
        private String roadType;
        private Double baseRate;
        private Integer priority;
        private Boolean isActive;
        private LocalDateTime updatedAt;

        // Constructors, getters, and setters
        public TollZoneCacheData() {}

        public static TollZoneCacheData fromTollZone(TollZone tollZone) {
            TollZoneCacheData cacheData = new TollZoneCacheData();
            cacheData.zoneId = tollZone.getZoneId();
            cacheData.zoneName = tollZone.getZoneName();
            cacheData.zoneCode = tollZone.getZoneCode();
            cacheData.roadType = tollZone.getRoadType().name();
            cacheData.baseRate = tollZone.getBaseRate().doubleValue();
            cacheData.priority = tollZone.getPriority();
            cacheData.isActive = tollZone.getIsActive();
            cacheData.updatedAt = tollZone.getUpdatedAt();
            return cacheData;
        }

        // Getters and setters
        public UUID getZoneId() { return zoneId; }
        public void setZoneId(UUID zoneId) { this.zoneId = zoneId; }
        
        public String getZoneName() { return zoneName; }
        public void setZoneName(String zoneName) { this.zoneName = zoneName; }
        
        public String getZoneCode() { return zoneCode; }
        public void setZoneCode(String zoneCode) { this.zoneCode = zoneCode; }
        
        public String getRoadType() { return roadType; }
        public void setRoadType(String roadType) { this.roadType = roadType; }
        
        public Double getBaseRate() { return baseRate; }
        public void setBaseRate(Double baseRate) { this.baseRate = baseRate; }
        
        public Integer getPriority() { return priority; }
        public void setPriority(Integer priority) { this.priority = priority; }
        
        public Boolean getIsActive() { return isActive; }
        public void setIsActive(Boolean isActive) { this.isActive = isActive; }
        
        public LocalDateTime getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    }

    /**
     * Cache data class for vehicle locations
     */
    public static class VehicleLocationCacheData {
        private String vehicleId;
        private Double latitude;
        private Double longitude;
        private Double altitude;
        private Double speed;
        private Double heading;
        private Integer satellites;
        private Double accuracy;
        private LocalDateTime timestamp;
        private Boolean isValid;

        // Constructors, getters, and setters
        public VehicleLocationCacheData() {}

        public static VehicleLocationCacheData fromLocationData(LocationData locationData) {
            VehicleLocationCacheData cacheData = new VehicleLocationCacheData();
            cacheData.vehicleId = locationData.getVehicleId();
            cacheData.latitude = locationData.getLatitude().doubleValue();
            cacheData.longitude = locationData.getLongitude().doubleValue();
            cacheData.altitude = locationData.getAltitude() != null ? locationData.getAltitude().doubleValue() : null;
            cacheData.speed = locationData.getSpeed() != null ? locationData.getSpeed().doubleValue() : null;
            cacheData.heading = locationData.getHeading() != null ? locationData.getHeading().doubleValue() : null;
            cacheData.satellites = locationData.getSatellites();
            cacheData.accuracy = locationData.getAccuracy() != null ? locationData.getAccuracy().doubleValue() : null;
            cacheData.timestamp = locationData.getTimestamp();
            cacheData.isValid = locationData.getIsValid();
            return cacheData;
        }

        // Getters and setters
        public String getVehicleId() { return vehicleId; }
        public void setVehicleId(String vehicleId) { this.vehicleId = vehicleId; }
        
        public Double getLatitude() { return latitude; }
        public void setLatitude(Double latitude) { this.latitude = latitude; }
        
        public Double getLongitude() { return longitude; }
        public void setLongitude(Double longitude) { this.longitude = longitude; }
        
        public Double getAltitude() { return altitude; }
        public void setAltitude(Double altitude) { this.altitude = altitude; }
        
        public Double getSpeed() { return speed; }
        public void setSpeed(Double speed) { this.speed = speed; }
        
        public Double getHeading() { return heading; }
        public void setHeading(Double heading) { this.heading = heading; }
        
        public Integer getSatellites() { return satellites; }
        public void setSatellites(Integer satellites) { this.satellites = satellites; }
        
        public Double getAccuracy() { return accuracy; }
        public void setAccuracy(Double accuracy) { this.accuracy = accuracy; }
        
        public LocalDateTime getTimestamp() { return timestamp; }
        public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
        
        public Boolean getIsValid() { return isValid; }
        public void setIsValid(Boolean isValid) { this.isValid = isValid; }
    }
}