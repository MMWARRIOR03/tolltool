package com.example.tollTool.integration;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.entity.*;
import com.example.tollTool.repository.*;
import com.example.tollTool.service.GPSProcessingService;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Acceptance check for the automatic GPS-to-toll path. */
class TollCollectionWorkflowIntegrationTest extends BaseIntegrationTest {
    @Autowired GPSProcessingService gps;
    @Autowired VehicleRepository vehicles;
    @Autowired TollZoneRepository zones;
    @Autowired RouteSegmentRepository segments;
    @Autowired TollTransactionRepository transactions;

    @Test
    void exitingZoneCreatesOneTollTransaction() {
        String vehicleId = "FLOW_" + UUID.randomUUID().toString().substring(0, 8);
        vehicles.saveAndFlush(Vehicle.builder().vehicleId(vehicleId).registrationNumber("MH12AB1234")
                .vehicleType(VehicleType.CAR).ownerId("FLOW_OWNER").deviceId("FLOW_DEVICE").build());
        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        TollZone zone = zones.saveAndFlush(TollZone.builder().zoneName("Flow zone").roadType(RoadType.HIGHWAY)
                .baseRate(new BigDecimal("2.50")).geofence(geometry.createPolygon(new Coordinate[]{
                        new Coordinate(77.0, 28.0), new Coordinate(77.1, 28.0),
                        new Coordinate(77.1, 28.1), new Coordinate(77.0, 28.1), new Coordinate(77.0, 28.0)})).build());
        LocalDateTime now = LocalDateTime.now();
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "76.999", now.minusMinutes(20))).getStatus());
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "77.01", now.minusMinutes(10))).getStatus());
        assertEquals("SUCCESS", gps.processLocationUpdate(location(vehicleId, "77.101", now.minusMinutes(1))).getStatus());
        var completed = segments.findByVehicleIdAndStatus(vehicleId, SegmentStatus.COMPLETED);
        assertEquals(1, completed.size(), "A zone exit must complete exactly one segment");
        assertEquals(zone.getZoneId(), completed.get(0).getTollZoneId());
        var tolls = transactions.findByVehicleIdOrderByTransactionTimeDesc(vehicleId);
        assertEquals(1, tolls.size(), "A completed segment must automatically create one toll transaction");
        assertEquals(completed.get(0).getSegmentId(), tolls.get(0).getRouteSegmentId());
    }

    private LocationUpdateRequest location(String vehicleId, String longitude, LocalDateTime time) {
        return LocationUpdateRequest.builder().vehicleId(vehicleId).deviceId("FLOW_DEVICE")
                .latitude(new BigDecimal("28.05")).longitude(new BigDecimal(longitude))
                .speed(new BigDecimal("45" )).accuracy(new BigDecimal("2"))
                .satellites(8).timestamp(time).build();
    }
}
