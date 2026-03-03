package com.example.tollTool.config;

import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * JPA configuration for the toll system.
 * Enables JPA auditing, repositories, and transaction management.
 * Supports spatial data operations with PostGIS.
 */
@Configuration
@EnableJpaRepositories(basePackages = "com.example.tollTool.repository")
@EnableJpaAuditing
@EnableTransactionManagement
public class JpaConfig {
    
    /**
     * GeometryFactory bean for creating JTS geometry objects
     * Used for spatial data operations in the toll system
     */
    @Bean
    public GeometryFactory geometryFactory() {
        return new GeometryFactory(new PrecisionModel(), 4326); // WGS84 SRID
    }
}