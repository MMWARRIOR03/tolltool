package com.example.tollTool.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for message retry and error handling.
 */
@Component
@ConfigurationProperties(prefix = "toll.system.messaging.retry")
public class MessageRetryProperties {

    private int maxRetryAttempts = 3;
    private long initialRetryDelay = 30000; // 30 seconds
    private double retryMultiplier = 2.0;
    private long maxRetryDelay = 300000; // 5 minutes
    private long dlqRetentionPeriod = 86400000; // 24 hours
    private long paymentDlqRetentionPeriod = 604800000; // 7 days
    private boolean enableRetryStatistics = true;
    private long alertCooldownPeriod = 300000; // 5 minutes

    // Queue depth thresholds
    private int gpsQueueThreshold = 1000;
    private int tollQueueThreshold = 500;
    private int paymentQueueThreshold = 200;
    private int fraudQueueThreshold = 100;
    private int dlqThreshold = 10;

    public int getMaxRetryAttempts() {
        return maxRetryAttempts;
    }

    public void setMaxRetryAttempts(int maxRetryAttempts) {
        this.maxRetryAttempts = maxRetryAttempts;
    }

    public long getInitialRetryDelay() {
        return initialRetryDelay;
    }

    public void setInitialRetryDelay(long initialRetryDelay) {
        this.initialRetryDelay = initialRetryDelay;
    }

    public double getRetryMultiplier() {
        return retryMultiplier;
    }

    public void setRetryMultiplier(double retryMultiplier) {
        this.retryMultiplier = retryMultiplier;
    }

    public long getMaxRetryDelay() {
        return maxRetryDelay;
    }

    public void setMaxRetryDelay(long maxRetryDelay) {
        this.maxRetryDelay = maxRetryDelay;
    }

    public long getDlqRetentionPeriod() {
        return dlqRetentionPeriod;
    }

    public void setDlqRetentionPeriod(long dlqRetentionPeriod) {
        this.dlqRetentionPeriod = dlqRetentionPeriod;
    }

    public long getPaymentDlqRetentionPeriod() {
        return paymentDlqRetentionPeriod;
    }

    public void setPaymentDlqRetentionPeriod(long paymentDlqRetentionPeriod) {
        this.paymentDlqRetentionPeriod = paymentDlqRetentionPeriod;
    }

    public boolean isEnableRetryStatistics() {
        return enableRetryStatistics;
    }

    public void setEnableRetryStatistics(boolean enableRetryStatistics) {
        this.enableRetryStatistics = enableRetryStatistics;
    }

    public long getAlertCooldownPeriod() {
        return alertCooldownPeriod;
    }

    public void setAlertCooldownPeriod(long alertCooldownPeriod) {
        this.alertCooldownPeriod = alertCooldownPeriod;
    }

    public int getGpsQueueThreshold() {
        return gpsQueueThreshold;
    }

    public void setGpsQueueThreshold(int gpsQueueThreshold) {
        this.gpsQueueThreshold = gpsQueueThreshold;
    }

    public int getTollQueueThreshold() {
        return tollQueueThreshold;
    }

    public void setTollQueueThreshold(int tollQueueThreshold) {
        this.tollQueueThreshold = tollQueueThreshold;
    }

    public int getPaymentQueueThreshold() {
        return paymentQueueThreshold;
    }

    public void setPaymentQueueThreshold(int paymentQueueThreshold) {
        this.paymentQueueThreshold = paymentQueueThreshold;
    }

    public int getFraudQueueThreshold() {
        return fraudQueueThreshold;
    }

    public void setFraudQueueThreshold(int fraudQueueThreshold) {
        this.fraudQueueThreshold = fraudQueueThreshold;
    }

    public int getDlqThreshold() {
        return dlqThreshold;
    }

    public void setDlqThreshold(int dlqThreshold) {
        this.dlqThreshold = dlqThreshold;
    }
}