package com.example.tollTool.repository;

import com.example.tollTool.entity.TollZone;
import com.example.tollTool.entity.RoadType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.math.BigDecimal;

@Repository
public interface TollZoneRepository extends JpaRepository<TollZone, UUID> {

       List<TollZone> findByIsActiveTrue();

       List<TollZone> findByRoadTypeAndIsActiveTrue(RoadType roadType);

       Optional<TollZone> findByZoneIdAndIsActiveTrue(UUID zoneId);

       Optional<TollZone> findByZoneCodeAndIsActiveTrue(String zoneCode);

       long countByRoadTypeAndIsActiveTrue(RoadType roadType);

       List<TollZone> findByIsActiveTrueAndBaseRateBetweenOrderByBaseRateAsc(BigDecimal minimum, BigDecimal maximum);

       List<TollZone> findByIsActiveTrueAndZoneNameContainingIgnoreCase(String zoneName);

       @Query("SELECT tz FROM TollZone tz WHERE tz.isActive = true AND ST_Contains(tz.geofence, ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)) = true")
       List<TollZone> findZonesContainingPoint(@Param("latitude") Double latitude,
                     @Param("longitude") Double longitude);

       @Query("SELECT tz FROM TollZone tz WHERE tz.isActive = true")
       List<TollZone> findNearbyZones(@Param("latitude") Double latitude,
                     @Param("longitude") Double longitude,
                     @Param("radiusKm") Double radiusKm);

       @Query("SELECT COUNT(tz) FROM TollZone tz WHERE tz.isActive = true")
       long countActiveZones();
}
