package com.example.tollTool.service;

import com.example.tollTool.dto.LocationUpdateRequest;
import com.example.tollTool.entity.OfflineGpsPoint;
import com.example.tollTool.repository.OfflineGpsPointRepository;
import com.example.tollTool.repository.LocationDataRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Slf4j
public class OfflineGpsReplayService {
    private final OfflineGpsStorageService storage;
    private final OfflineGpsPointRepository points;
    private final LocationDataRepository locations;
    private final GPSProcessingService gps;
    private final ObjectMapper mapper;
    private final AtomicInteger nextReplayPage = new AtomicInteger();

    public Receipt submit(LocationUpdateRequest request) {
        UUID id = storage.enqueue(request); // committed before any processing
        drain(request.getVehicleId(), request.getDeviceId(), request.getSequenceEpoch());
        var point = points.findById(id).orElseThrow();
        return new Receipt(point.getId(), point.getState(), point.getLocationId(), point.getReason());
    }

    public java.util.Optional<Receipt> receipt(UUID id) {
        return points.findById(id).map(point -> new Receipt(point.getId(), point.getState(), point.getLocationId(), point.getReason()));
    }

    /** Retry buffered streams after a restart, including streams with no new device request. */
    @Scheduled(initialDelayString = "${app.gps.replay.initial-delay-ms:60000}",
            fixedDelayString = "${app.gps.replay.retry-delay-ms:60000}")
    public void replayBuffered() {
        int pageNumber = Math.max(0, nextReplayPage.get());
        var page = points.findByState(OfflineGpsPoint.State.BUFFERED,
                PageRequest.of(pageNumber, 100, Sort.by("createdAt").ascending().and(Sort.by("id"))));
        if (page.isEmpty()) {
            nextReplayPage.set(0);
            return;
        }
        nextReplayPage.set(page.hasNext() ? pageNumber + 1 : 0);
        page.getContent().stream().map(p -> new Stream(p.getVehicleId(), p.getDeviceId(), p.getSequenceEpoch()))
                .distinct().forEach(stream -> {
                    try {
                        drain(stream.vehicleId(), stream.deviceId(), stream.epoch());
                    } catch (RuntimeException e) {
                        log.warn("Could not retry offline GPS stream for vehicle {}", stream.vehicleId(), e);
                    }
                });
    }

    private record Stream(String vehicleId, String deviceId, UUID epoch) {}

    private void drain(String vehicleId, String deviceId, UUID epoch) {
        for (int batch = 0; batch < 20; batch++) {
            var pending = points.findByVehicleIdAndDeviceIdAndSequenceEpochAndStateInOrderBySequenceNumberAsc(vehicleId, deviceId, epoch,
                    List.of(OfflineGpsPoint.State.BUFFERED, OfflineGpsPoint.State.REVIEW_REQUIRED), PageRequest.of(0, 500));
            if (pending.isEmpty()) return;
            for (var point : pending) {
            if (point.getState() == OfflineGpsPoint.State.REVIEW_REQUIRED) return;
            try {
                var request = mapper.readValue(point.getPayload(), LocationUpdateRequest.class);
                var response = gps.processBufferedLocationUpdate(request, point.getCredentialVersion());
                if ("SUCCESS".equals(response.getStatus())) {
                    boolean held = response.getMessage() != null && response.getMessage().contains("held for review");
                    points.finish(point.getId(), held ? OfflineGpsPoint.State.REVIEW_REQUIRED : OfflineGpsPoint.State.PROCESSED,
                            response.getLocationId(), held ? "GPS point held for review" : null);
                    if (held) return;
                } else if ("VALIDATION_ERROR".equals(response.getStatus())) {
                    String reason = String.join("; ", response.getValidationErrors() == null ? List.of("GPS validation failed") : response.getValidationErrors());
                    boolean gap = reason.contains("sequence has a gap or is out of order");
                    boolean overtaken = gap && locations.findTopByVehicleIdAndReplayDeviceIdAndSequenceEpochOrderBySequenceNumberDesc(
                            vehicleId, deviceId, epoch).map(last -> point.getSequenceNumber() < last.getSequenceNumber()).orElse(false);
                    log.debug("Offline GPS point {} could not be processed: {}", point.getId(), reason);
                    if (!gap || overtaken) {
                        points.finish(point.getId(), OfflineGpsPoint.State.REVIEW_REQUIRED, null, reason.length() > 500 ? reason.substring(0, 500) : reason);
                    }
                    return;
                } else {
                    log.debug("Offline GPS point {} remains buffered: status={}, message={}", point.getId(), response.getStatus(), response.getMessage());
                    return;
                }
            } catch (Exception e) {
                log.warn("Offline GPS point {} remains buffered after processing failed", point.getId(), e);
                return;
            }
        }
            if (pending.size() < 500) return;
        }
    }

    public record Receipt(UUID id, OfflineGpsPoint.State state, UUID locationId, String reason) {}
}
