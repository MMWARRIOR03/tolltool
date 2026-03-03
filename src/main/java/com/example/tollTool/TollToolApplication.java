package com.example.tollTool;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.example.tollTool.config.TollSystemProperties;

/**
 * Main application class for the GPS-Based Dynamic Toll Collection System.
 * 
 * This system provides:
 * - Real-time GPS tracking and toll calculation
 * - Dynamic pricing based on traffic and conditions
 * - Fraud detection and security features
 * - Event-driven messaging with RabbitMQ
 * - Real-time dashboard and mobile app support
 */
@SpringBootApplication
@EnableConfigurationProperties(TollSystemProperties.class)
@EnableAsync
@EnableScheduling
public class TollToolApplication {

	public static void main(String[] args) {
		SpringApplication.run(TollToolApplication.class, args);
	}

}
