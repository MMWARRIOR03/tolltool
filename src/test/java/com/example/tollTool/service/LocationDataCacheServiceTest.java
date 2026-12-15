package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.entity.TollZone;
import com.example.tollTool.entity.RoadType;
import com.example.tollTool.repository.TollZoneRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for LocationDataCacheService
 */
@ExtendWith(MockitoExtension.class)
class LocationDataCacheServiceTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private TollZoneRepository tollZoneRepository;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    private LocationDataCacheService cacheService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        cacheService = new LocationDataCacheService(redisTemplate, tollZoneRepository, objectMapper);
    }

    @Test
    void testCacheLatestLocationForVehicle() {
        // Given
        String vehicleId = "TEST_VEHICLE_001";
        LocationData locationData = LocationData.builder()
            .vehicleId(vehicleId)
            .latitude(BigDecimal.valueOf(19.0760))
            .longitude(BigDecimal.valueOf(72.8777))
            .timestamp(LocalDateTime.now())
            .isValid(true)
            .build();

        // When
        cacheService.cacheLatestLocationForVehicle(vehicleId, locationData);

        // Then
        verify(valueOperations).set(eq("vehicle_location:" + vehicleId), any(), any());
    }

    @Test
    void testGetCachedLatestLocation() {
        // Given
        String vehicleId = "TEST_VEHICLE_001";
        LocationDataCacheService.VehicleLocationCacheData cacheData = 
            new LocationDataCacheService.VehicleLocationCacheData();
        cacheData.setVehicleId(vehicleId);
        cacheData.setLatitude(19.0760);
        cacheData.setLongitude(72.8777);

        when(valueOperations.get("vehicle_location:" + vehicleId)).thenReturn(cacheData);

        // When
        LocationDataCacheService.VehicleLocationCacheData result = 
            cacheService.getCachedLatestLocation(vehicleId);

        // Then
        assertNotNull(result);
        assertEquals(vehicleId, result.getVehicleId());
        assertEquals(19.0760, result.getLatitude());
        assertEquals(72.8777, result.getLongitude());
    }

    @Test
    void testCacheTollZone() {
        // Given
        TollZone tollZone = TollZone.builder()
            .zoneId(UUID.randomUUID())
            .zoneName("Test Zone")
            .roadType(RoadType.HIGHWAY)
            .baseRate(BigDecimal.valueOf(2.50))
            .priority(5)
            .isActive(true)
            .build();

        // When
        cacheService.cacheTollZone(tollZone);

        // Then
        verify(valueOperations).set(eq("toll_zone:" + tollZone.getZoneId().toString()), any(), any());
    }

    @Test
    void testGetCacheStatistics() {
        // Given
        when(redisTemplate.keys("toll_zone:*")).thenReturn(Set.of("toll_zone:1", "toll_zone:2"));
        when(redisTemplate.keys("vehicle_location:*")).thenReturn(Set.of("vehicle_location:1"));
        when(redisTemplate.hasKey("active_toll_zones")).thenReturn(true);

        // When
        Map<String, Object> stats = cacheService.getCacheStatistics();

        // Then
        assertNotNull(stats);
        assertTrue(stats.containsKey("tollZoneCount"));
        assertTrue(stats.containsKey("vehicleLocationCount"));
        assertTrue(stats.containsKey("activeZonesCached"));
    }

    @Test
    void testClearVehicleCache() {
        // Given
        String vehicleId = "TEST_VEHICLE_001";

        // When
        cacheService.clearVehicleCache(vehicleId);

        // Then
        verify(redisTemplate).delete(any(Set.class));
    }

    @Test
    void testCacheActiveTollZones() {
        // Given
        List<TollZone> activeTollZones = List.of(
            TollZone.builder()
                .zoneId(UUID.randomUUID())
                .zoneName("Zone 1")
                .roadType(RoadType.HIGHWAY)
                .baseRate(BigDecimal.valueOf(2.50))
                .isActive(true)
                .build(),
            TollZone.builder()
                .zoneId(UUID.randomUUID())
                .zoneName("Zone 2")
                .roadType(RoadType.URBAN_TOLL_ROAD)
                .baseRate(BigDecimal.valueOf(1.50))
                .isActive(true)
                .build()
        );

        when(tollZoneRepository.findByIsActiveTrue()).thenReturn(activeTollZones);

        // When
        cacheService.cacheActiveTollZones();

        // Then
        verify(tollZoneRepository).findByIsActiveTrue();
        verify(valueOperations).set(eq("active_toll_zones"), any(), any());
        verify(valueOperations, times(2)).set(startsWith("toll_zone:"), any(), any());
    }
}
