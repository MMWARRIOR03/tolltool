package com.example.tollTool.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Configuration
public class ExternalSystemConfig {

    @Autowired
    private ExternalSystemProperties externalSystemProperties;

    /**
     * RestTemplate configured for external system calls
     */
    @Bean("externalSystemRestTemplate")
    public RestTemplate externalSystemRestTemplate(RestTemplateBuilder builder) {
        List<ClientHttpRequestInterceptor> interceptors = new ArrayList<>();
        
        // Add logging interceptor
        interceptors.add(new ExternalSystemLoggingInterceptor());
        
        // Add security interceptor
        interceptors.add(new ExternalSystemSecurityInterceptor());
        
        return builder
                .setConnectTimeout(Duration.ofSeconds(30))
                .setReadTimeout(Duration.ofSeconds(60))
                .interceptors(interceptors)
                .build();
    }

    /**
     * RestTemplate specifically configured for RTO calls
     */
    @Bean("rtoRestTemplate")
    public RestTemplate rtoRestTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(externalSystemProperties.getRto().getTimeout())
                .setReadTimeout(externalSystemProperties.getRto().getTimeout().multipliedBy(2))
                .interceptors(new ExternalSystemLoggingInterceptor())
                .build();
    }

    /**
     * RestTemplate specifically configured for Government calls
     */
    @Bean("governmentRestTemplate")
    public RestTemplate governmentRestTemplate(RestTemplateBuilder builder) {
        return builder
                .setConnectTimeout(externalSystemProperties.getGovernment().getTimeout())
                .setReadTimeout(externalSystemProperties.getGovernment().getTimeout().multipliedBy(2))
                .interceptors(new ExternalSystemLoggingInterceptor())
                .build();
    }
}