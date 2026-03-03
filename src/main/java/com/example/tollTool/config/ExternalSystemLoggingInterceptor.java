package com.example.tollTool.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class ExternalSystemLoggingInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(ExternalSystemLoggingInterceptor.class);

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, 
                                      ClientHttpRequestExecution execution) throws IOException {
        
        long startTime = System.currentTimeMillis();
        
        // Log request
        logger.info("External API Request: {} {} to {}", 
            request.getMethod(), request.getURI(), getServiceName(request.getURI().toString()));
        
        if (logger.isDebugEnabled()) {
            logger.debug("Request Headers: {}", request.getHeaders());
            if (body.length > 0) {
                String requestBody = new String(body, StandardCharsets.UTF_8);
                // Mask sensitive data in logs
                String maskedBody = maskSensitiveData(requestBody);
                logger.debug("Request Body: {}", maskedBody);
            }
        }

        ClientHttpResponse response = null;
        try {
            response = execution.execute(request, body);
            
            long duration = System.currentTimeMillis() - startTime;
            
            // Log response
            logger.info("External API Response: {} from {} in {}ms", 
                response.getStatusCode(), getServiceName(request.getURI().toString()), duration);
            
            if (logger.isDebugEnabled()) {
                logger.debug("Response Headers: {}", response.getHeaders());
            }
            
            return response;
            
        } catch (IOException e) {
            long duration = System.currentTimeMillis() - startTime;
            logger.error("External API Error: {} to {} after {}ms - {}", 
                request.getMethod(), getServiceName(request.getURI().toString()), duration, e.getMessage());
            throw e;
        }
    }

    private String getServiceName(String uri) {
        if (uri.contains("rto.gov.in")) {
            return "RTO";
        } else if (uri.contains("gov.in")) {
            return "GOVERNMENT";
        } else {
            return "EXTERNAL";
        }
    }

    private String maskSensitiveData(String data) {
        // Mask API keys, passwords, and other sensitive information
        return data
            .replaceAll("\"api_key\"\\s*:\\s*\"[^\"]+\"", "\"api_key\":\"***MASKED***\"")
            .replaceAll("\"secret_key\"\\s*:\\s*\"[^\"]+\"", "\"secret_key\":\"***MASKED***\"")
            .replaceAll("\"password\"\\s*:\\s*\"[^\"]+\"", "\"password\":\"***MASKED***\"")
            .replaceAll("\"client_secret\"\\s*:\\s*\"[^\"]+\"", "\"client_secret\":\"***MASKED***\"")
            .replaceAll("\"aadhar_number\"\\s*:\\s*\"[^\"]+\"", "\"aadhar_number\":\"***MASKED***\"")
            .replaceAll("\"pan_number\"\\s*:\\s*\"[^\"]+\"", "\"pan_number\":\"***MASKED***\"");
    }
}