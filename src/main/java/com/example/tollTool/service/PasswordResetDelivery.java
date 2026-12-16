package com.example.tollTool.service;

public interface PasswordResetDelivery {
    boolean isEnabled();
    void deliver(String email, String token);
}
