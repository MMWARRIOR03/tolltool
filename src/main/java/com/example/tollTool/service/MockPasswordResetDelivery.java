package com.example.tollTool.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory testing delivery; no real email is sent. */
@Service
public class MockPasswordResetDelivery implements PasswordResetDelivery {
    private final Map<String, String> messages = new ConcurrentHashMap<>();
    @Value("${app.password-reset.mock-enabled:false}")
    private boolean enabled;

    public boolean isEnabled() { return enabled; }
    public void deliver(String email, String token) {
        if (!enabled) throw new IllegalStateException("Mock password recovery is disabled");
        messages.put(email, token);
    }
    public String getTokenForTesting(String email) { return messages.get(email); }
}
