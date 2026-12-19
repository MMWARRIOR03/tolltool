package com.example.tollTool.service;

import com.example.tollTool.entity.LocationData;
import com.example.tollTool.repository.LocationDataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Fail-closed checks for a candidate in its historical, rather than current, context. */
@Service
@RequiredArgsConstructor
public class HistoricalGpsValidationService {
    private final GPSValidationService gps;
    private final FraudDetectionService fraud;
    private final LocationDataRepository locations;
    @Value("${toll.fraud.duplicate-coordinate-threshold:10}") private int duplicateThreshold;

    public void validate(List<LocationData> observations, int index) {
        if (observations == null || index <= 0 || index >= observations.size() - 1) {
            throw new IllegalStateException("Replacement requires trusted observations on both sides");
        }
        var candidate = observations.get(index);
        var before = observations.get(index - 1);
        var after = observations.get(index + 1);
        if (candidate.getTimestamp() == null || before.getTimestamp() == null || after.getTimestamp() == null
                || !before.getTimestamp().isBefore(candidate.getTimestamp())
                || !candidate.getTimestamp().isBefore(after.getTimestamp())
                || !candidate.getVehicleId().equals(before.getVehicleId()) || !candidate.getVehicleId().equals(after.getVehicleId())
                || !before.isReliable() || !after.isReliable()) {
            throw new IllegalStateException("Replacement has inconsistent surrounding observations");
        }
        var gpsResult = gps.validateLocationData(candidate);
        if (!candidate.isReliable() || gpsResult == null || !gpsResult.isReliable()
                || gps.detectTeleportation(before, candidate) || gps.detectTeleportation(candidate, after)
                || fraud.detectSpeedAnomaly(candidate) || fraud.detectInvalidCoordinates(candidate)
                || fraud.detectTeleportation(before, candidate) || fraud.detectTeleportation(candidate, after)) {
            throw new IllegalStateException("Replacement failed historical GPS or movement validation");
        }
        var preceding = new ArrayList<>(observations.subList(Math.max(0, index - 5), index));
        Collections.reverse(preceding);
        var including = new ArrayList<LocationData>();
        including.add(candidate);
        including.addAll(preceding);
        var following = new ArrayList<LocationData>();
        following.add(after);
        following.addAll(including);
        if (fraud.detectGPSSpoofing(candidate, preceding) || fraud.detectReportingAnomaly(candidate, including)
                || fraud.detectReportingAnomaly(after, following)
                || locations.countHistoricalCoordinateDuplicates(candidate.getVehicleId(), candidate.getLatitude(), candidate.getLongitude(),
                        candidate.getTimestamp().minusMinutes(5), candidate.getTimestamp()) >= duplicateThreshold) {
            throw new IllegalStateException("Replacement failed historical fraud checks");
        }
    }
}
