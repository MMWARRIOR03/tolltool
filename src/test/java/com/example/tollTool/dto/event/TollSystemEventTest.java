package com.example.tollTool.dto.event;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TollSystemEventTest {
    @Test
    void builderProvidesAnEventIdAndTimestamp() {
        var event = FraudDetectedEvent.builder().vehicleId("VEHICLE").build();
        assertNotNull(event.getEventId());
        assertNotNull(event.getTimestamp());
    }
}
