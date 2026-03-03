package com.example.tollTool.aspect;

import com.example.tollTool.service.MetricsService;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * Aspect for automatically instrumenting methods with metrics
 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class MetricsAspect {

    private final MetricsService metricsService;

    /**
     * Instrument toll calculation methods
     */
    @Around("execution(* com.example.tollTool.service.TollCalculationService.*(..))")
    public Object instrumentTollCalculation(ProceedingJoinPoint joinPoint) throws Throwable {
        Timer.Sample sample = metricsService.startTollCalculationTimer();
        
        try {
            Object result = joinPoint.proceed();
            
            // If this is a successful toll calculation, increment counter
            if (joinPoint.getSignature().getName().contains("calculate")) {
                metricsService.incrementTollTransactionCount();
            }
            
            return result;
        } catch (Exception e) {
            // Record error
            metricsService.incrementTollTransactionError(e.getClass().getSimpleName());
            throw e;
        } finally {
            metricsService.recordTollCalculationTime(sample);
        }
    }

    /**
     * Instrument GPS processing methods
     */
    @Around("execution(* com.example.tollTool.service.GPSProcessingService.*(..))")
    public Object instrumentGpsProcessing(ProceedingJoinPoint joinPoint) throws Throwable {
        Timer.Sample sample = metricsService.startGpsProcessingTimer();
        
        try {
            Object result = joinPoint.proceed();
            
            // If this is GPS data processing, increment counter
            if (joinPoint.getSignature().getName().contains("process")) {
                metricsService.incrementGpsDataPointsCount();
            }
            
            return result;
        } catch (Exception e) {
            // Record GPS validation error
            metricsService.incrementGpsValidationError(e.getClass().getSimpleName());
            throw e;
        } finally {
            metricsService.recordGpsProcessingTime(sample);
        }
    }

    /**
     * Instrument fraud detection methods
     */
    @Around("execution(* com.example.tollTool.service.FraudDetectionService.*(..))")
    public Object instrumentFraudDetection(ProceedingJoinPoint joinPoint) throws Throwable {
        Timer.Sample sample = metricsService.startFraudDetectionTimer();
        
        try {
            Object result = joinPoint.proceed();
            return result;
        } finally {
            metricsService.recordFraudDetectionTime(sample);
        }
    }

    /**
     * Instrument payment processing methods
     */
    @Around("execution(* com.example.tollTool.service.PaymentService.*(..))")
    public Object instrumentPaymentProcessing(ProceedingJoinPoint joinPoint) throws Throwable {
        try {
            return joinPoint.proceed();
        } catch (Exception e) {
            // Record payment failure
            metricsService.incrementPaymentFailure(e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * Instrument database operations
     */
    @Around("execution(* com.example.tollTool.repository.*.*(..))")
    public Object instrumentDatabaseOperations(ProceedingJoinPoint joinPoint) throws Throwable {
        Timer.Sample sample = metricsService.startDatabaseQueryTimer();
        
        try {
            return joinPoint.proceed();
        } finally {
            String methodName = joinPoint.getSignature().getName();
            String repositoryName = joinPoint.getTarget().getClass().getSimpleName();
            String queryType = repositoryName + "." + methodName;
            
            metricsService.recordDatabaseQueryTime(sample, queryType);
        }
    }
}