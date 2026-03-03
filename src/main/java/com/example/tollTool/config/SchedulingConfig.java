package com.example.tollTool.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Configuration class to enable scheduled tasks for location data cleanup
 * and other periodic maintenance operations.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
    // This class enables @Scheduled annotations throughout the application
}