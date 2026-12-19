package com.example.tollTool.repository;

import com.example.tollTool.entity.OfflineGpsPoint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

public interface OfflineGpsPointRepository extends JpaRepository<OfflineGpsPoint, UUID> {
    Optional<OfflineGpsPoint> findByVehicleIdAndDeviceIdAndSequenceEpochAndSequenceNumber(String vehicleId, String deviceId, UUID epoch, Long number);
    Page<OfflineGpsPoint> findByState(OfflineGpsPoint.State state, Pageable pageable);
    long countByVehicleIdAndStateIn(String vehicleId, Collection<OfflineGpsPoint.State> states);
    boolean existsByVehicleIdAndStateIn(String vehicleId, Collection<OfflineGpsPoint.State> states);
    boolean existsByLocationIdAndVehicleIdAndDeviceIdAndCredentialVersionAndDeviceAuthenticatedTrueAndState(
            UUID locationId, String vehicleId, String deviceId, String credentialVersion, OfflineGpsPoint.State state);
    @Query("SELECT CASE WHEN COUNT(p) > 0 THEN true ELSE false END FROM OfflineGpsPoint p WHERE p.vehicleId = :vehicleId " +
            "AND p.state IN :states AND (p.state = :reviewState OR p.deviceId <> :deviceId OR p.sequenceEpoch <> :epoch OR p.sequenceNumber < :number)")
    boolean hasEarlierOrConflictingPending(@Param("vehicleId") String vehicleId, @Param("deviceId") String deviceId,
            @Param("epoch") UUID epoch, @Param("number") Long number,
            @Param("states") Collection<OfflineGpsPoint.State> states, @Param("reviewState") OfflineGpsPoint.State reviewState);
    List<OfflineGpsPoint> findByVehicleIdAndDeviceIdAndSequenceEpochAndStateInOrderBySequenceNumberAsc(String vehicleId, String deviceId, UUID epoch, Collection<OfflineGpsPoint.State> states, Pageable page);
    @Modifying(clearAutomatically = true, flushAutomatically = true) @Transactional
    @Query("UPDATE OfflineGpsPoint p SET p.state = :state, p.locationId = :locationId, p.reason = :reason WHERE p.id = :id AND p.state = com.example.tollTool.entity.OfflineGpsPoint.State.BUFFERED")
    int finish(@Param("id") UUID id, @Param("state") OfflineGpsPoint.State state, @Param("locationId") UUID locationId, @Param("reason") String reason);
}
