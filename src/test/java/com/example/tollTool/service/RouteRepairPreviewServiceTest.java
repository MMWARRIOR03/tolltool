package com.example.tollTool.service;

import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.*;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@org.mockito.junit.jupiter.MockitoSettings(strictness = org.mockito.quality.Strictness.LENIENT)
class RouteRepairPreviewServiceTest {
    @Mock RouteSegmentRepository segments;
    @Mock RouteReviewRepository reviews;
    @Mock LocationDataRepository locations;
    @Mock VehicleRepository vehicles;
    @Mock TollZoneRepository zones;
    @Mock OfflineGpsPointRepository inbox;
    @Mock HistoricalGpsValidationService historicalValidation;
    @Mock OfflineGpsEvidenceService offlineEvidence;
    @InjectMocks RouteRepairPreviewService preview;
    UUID segmentId, holdId, exitId, replacementId;
    LocationData replacement;
    LocalDateTime entry;

    @BeforeEach void setup() {
        segmentId=UUID.randomUUID(); holdId=UUID.randomUUID(); exitId=UUID.randomUUID(); replacementId=UUID.randomUUID();
        entry=LocalDateTime.now().minusMinutes(10);
        var geometry=new GeometryFactory(new PrecisionModel(),4326);
        var zoneId=UUID.randomUUID();
        var zone=TollZone.builder().zoneId(zoneId).geofence(geometry.createPolygon(new Coordinate[]{
                new Coordinate(77,28),new Coordinate(77.01,28),new Coordinate(77.01,28.01),new Coordinate(77,28.01),new Coordinate(77,28)})).build();
        var route=RouteSegment.builder().segmentId(segmentId).vehicleId("VEHICLE").tollZoneId(zoneId)
                .entryTime(entry).entryPoint(geometry.createPoint(new Coordinate(77.001,28.005)))
                .status(SegmentStatus.FRAUD_SUSPECTED).fraudFlags("UNTRUSTED_GPS_UPDATE").holdLocationId(holdId).build();
        var first=point(UUID.randomUUID(),entry,"77.001",true);
        var invalid=point(holdId,entry.plusMinutes(1),"77.003",false);
        replacement=point(replacementId,entry.plusMinutes(1),"77.004",true);
        replacement.setReplayDeviceId("DEVICE"); replacement.setSequenceEpoch(UUID.randomUUID()); replacement.setSequenceNumber(1L);
        var exit=point(exitId,entry.plusMinutes(2),"77.011",true);
        when(segments.findById(segmentId)).thenReturn(Optional.of(route));
        when(locations.findById(holdId)).thenReturn(Optional.of(invalid));
        when(locations.findById(exitId)).thenReturn(Optional.of(exit));
        when(vehicles.findById("VEHICLE")).thenReturn(Optional.of(Vehicle.builder().deviceId("DEVICE").deviceCredentialVersion("VERSION").build()));
        when(inbox.existsByLocationIdAndVehicleIdAndDeviceIdAndCredentialVersionAndDeviceAuthenticatedTrueAndState(
                replacementId,"VEHICLE","DEVICE","VERSION",OfflineGpsPoint.State.PROCESSED)).thenReturn(true);
        when(zones.findById(zoneId)).thenReturn(Optional.of(zone));
        when(locations.findRepairWindow(eq("VEHICLE"),eq(entry),eq(exit.getTimestamp()),any())).thenReturn(new PageImpl<>(List.of(first,invalid,replacement,exit)));
    }

    @Test void previewsReliableReplacementWithoutChangingOrBillingJourney() {
        var result=preview.preview(segmentId,exitId,Map.of(holdId,replacementId));
        assertTrue(result.distanceKm().signum()>0);
        assertEquals(1,result.replacedPoints());
        assertFalse(result.billable());
        verify(segments,never()).save(any());
        verify(inbox).existsByVehicleIdAndStateIn(eq("VEHICLE"), any());
    }

    @Test void rejectsReplacementWithoutDeviceProvenance() {
        when(inbox.existsByLocationIdAndVehicleIdAndDeviceIdAndCredentialVersionAndDeviceAuthenticatedTrueAndState(
                replacementId,"VEHICLE","DEVICE","VERSION",OfflineGpsPoint.State.PROCESSED)).thenReturn(false);
        assertThrows(IllegalStateException.class,()->preview.preview(segmentId,exitId,Map.of(holdId,replacementId)));
    }

    @Test void rejectsMissingReplacement() {
        assertThrows(IllegalStateException.class,()->preview.preview(segmentId,exitId,Map.of()));
    }

    @Test void previewsQuarantinedDeviceEvidenceWithoutPersistingIt() {
        var current = locations.findRepairWindow("VEHICLE",entry,entry.plusMinutes(2),org.springframework.data.domain.PageRequest.of(0,1001));
        var withoutReplacement = current.getContent().stream().filter(p -> !p.getLocationId().equals(replacementId)).toList();
        when(locations.findRepairWindow(eq("VEHICLE"),eq(entry),eq(entry.plusMinutes(2)),any()))
                .thenReturn(new PageImpl<>(withoutReplacement));
        when(offlineEvidence.loadValidated(replacementId))
                .thenReturn(new OfflineGpsEvidenceService.Validated(replacement,withoutReplacement.get(0).getLocationId(),exitId));
        var result = preview.preview(segmentId,exitId,Map.of(holdId,replacementId));
        assertFalse(result.billable());
        assertEquals(1,result.replacedPoints());
        verify(locations,never()).save(any());
    }

    private LocationData point(UUID id, LocalDateTime timestamp, String longitude, boolean valid) {
        return LocationData.builder().locationId(id).vehicleId("VEHICLE").latitude(new BigDecimal("28.005"))
                .longitude(new BigDecimal(longitude)).timestamp(timestamp).isValid(valid)
                .accuracy(new BigDecimal("2")).satellites(8).build();
    }
}
