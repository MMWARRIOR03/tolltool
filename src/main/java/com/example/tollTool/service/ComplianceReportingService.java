package com.example.tollTool.service;

import com.example.tollTool.dto.ComplianceReportResponse;
import com.example.tollTool.repository.TollTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
public class ComplianceReportingService {

    private static final Logger logger = LoggerFactory.getLogger(ComplianceReportingService.class);

    @Autowired
    private GovernmentIntegrationService governmentIntegrationService;

    @Autowired
    private TollTransactionRepository tollTransactionRepository;

    @Autowired
    private SecurityAuditService securityAuditService;

    /**
     * Automated daily compliance reporting to government
     * Runs every day at 2:00 AM
     */
    @Scheduled(cron = "0 0 2 * * *")
    public void submitDailyComplianceReport() {
        logger.info("Starting automated daily compliance report submission");
        
        try {
            LocalDateTime reportDate = LocalDateTime.now().minusDays(1);
            LocalDateTime startOfDay = reportDate.toLocalDate().atStartOfDay();
            LocalDateTime endOfDay = reportDate.toLocalDate().atTime(23, 59, 59);
            
            // Gather daily transaction summary data
            Map<String, Object> summaryData = gatherDailyTransactionSummary(startOfDay, endOfDay);
            
            // Submit to government
            ComplianceReportResponse response = governmentIntegrationService
                .submitDailyTransactionSummary(reportDate, summaryData);
            
            if (response.isSuccess()) {
                logger.info("Daily compliance report submitted successfully for date: {}", reportDate.toLocalDate());
                securityAuditService.logSecurityEvent("DAILY_COMPLIANCE_REPORT_SUCCESS", 
                    Map.of("reportDate", reportDate.toLocalDate().toString(), 
                           "submissionId", response.getSubmissionId()));
            } else {
                logger.error("Daily compliance report submission failed for date: {} - {}", 
                    reportDate.toLocalDate(), response.getMessage());
                securityAuditService.logSecurityEvent("DAILY_COMPLIANCE_REPORT_FAILED", 
                    Map.of("reportDate", reportDate.toLocalDate().toString(), 
                           "reason", response.getMessage()));
            }
            
        } catch (Exception e) {
            logger.error("Error during automated daily compliance reporting", e);
            securityAuditService.logSecurityEvent("DAILY_COMPLIANCE_REPORT_ERROR", 
                Map.of("error", e.getMessage()));
        }
    }

    /**
     * Automated monthly revenue reporting to government
     * Runs on the 1st day of every month at 3:00 AM
     */
    @Scheduled(cron = "0 0 3 1 * *")
    public void submitMonthlyRevenueReport() {
        logger.info("Starting automated monthly revenue report submission");
        
        try {
            LocalDateTime reportMonth = LocalDateTime.now().minusMonths(1);
            LocalDateTime startOfMonth = reportMonth.toLocalDate().withDayOfMonth(1).atStartOfDay();
            LocalDateTime endOfMonth = reportMonth.toLocalDate()
                .withDayOfMonth(reportMonth.toLocalDate().lengthOfMonth())
                .atTime(23, 59, 59);
            
            // Gather monthly revenue data
            Map<String, Object> revenueData = gatherMonthlyRevenueData(startOfMonth, endOfMonth);
            
            // Submit to government
            ComplianceReportResponse response = governmentIntegrationService
                .submitMonthlyRevenueReport(reportMonth, revenueData);
            
            if (response.isSuccess()) {
                logger.info("Monthly revenue report submitted successfully for month: {}", 
                    reportMonth.toLocalDate().withDayOfMonth(1));
                securityAuditService.logSecurityEvent("MONTHLY_REVENUE_REPORT_SUCCESS", 
                    Map.of("reportMonth", reportMonth.toLocalDate().withDayOfMonth(1).toString(), 
                           "submissionId", response.getSubmissionId()));
            } else {
                logger.error("Monthly revenue report submission failed for month: {} - {}", 
                    reportMonth.toLocalDate().withDayOfMonth(1), response.getMessage());
                securityAuditService.logSecurityEvent("MONTHLY_REVENUE_REPORT_FAILED", 
                    Map.of("reportMonth", reportMonth.toLocalDate().withDayOfMonth(1).toString(), 
                           "reason", response.getMessage()));
            }
            
        } catch (Exception e) {
            logger.error("Error during automated monthly revenue reporting", e);
            securityAuditService.logSecurityEvent("MONTHLY_REVENUE_REPORT_ERROR", 
                Map.of("error", e.getMessage()));
        }
    }

    private Map<String, Object> gatherDailyTransactionSummary(LocalDateTime startOfDay, LocalDateTime endOfDay) {
        Map<String, Object> summaryData = new HashMap<>();
        
        try {
            // Get transaction counts and amounts
            Long totalTransactions = tollTransactionRepository.countByTransactionTimeBetween(startOfDay, endOfDay);
            BigDecimal totalRevenue = tollTransactionRepository.sumAmountByTransactionTimeBetween(startOfDay, endOfDay);
            
            if (totalRevenue == null) {
                totalRevenue = BigDecimal.ZERO;
            }
            
            // Get transaction breakdown by status
            Long successfulTransactions = tollTransactionRepository
                .countByTransactionTimeBetweenAndStatus(startOfDay, endOfDay, "COMPLETED");
            Long failedTransactions = tollTransactionRepository
                .countByTransactionTimeBetweenAndStatus(startOfDay, endOfDay, "FAILED");
            Long pendingTransactions = tollTransactionRepository
                .countByTransactionTimeBetweenAndStatus(startOfDay, endOfDay, "PENDING");
            
            summaryData.put("report_date", startOfDay.toLocalDate().toString());
            summaryData.put("total_transactions", totalTransactions);
            summaryData.put("total_revenue", totalRevenue.toString());
            summaryData.put("successful_transactions", successfulTransactions);
            summaryData.put("failed_transactions", failedTransactions);
            summaryData.put("pending_transactions", pendingTransactions);
            summaryData.put("currency", "INR");
            summaryData.put("system_version", "1.0.0");
            summaryData.put("generated_at", LocalDateTime.now().toString());
            
        } catch (Exception e) {
            logger.error("Error gathering daily transaction summary", e);
            summaryData.put("error", "Failed to gather transaction data: " + e.getMessage());
        }
        
        return summaryData;
    }

    private Map<String, Object> gatherMonthlyRevenueData(LocalDateTime startOfMonth, LocalDateTime endOfMonth) {
        Map<String, Object> revenueData = new HashMap<>();
        
        try {
            // Get monthly totals
            Long totalTransactions = tollTransactionRepository.countByTransactionTimeBetween(startOfMonth, endOfMonth);
            BigDecimal totalRevenue = tollTransactionRepository.sumAmountByTransactionTimeBetween(startOfMonth, endOfMonth);
            
            if (totalRevenue == null) {
                totalRevenue = BigDecimal.ZERO;
            }
            
            // Get unique vehicle count
            Long uniqueVehicles = tollTransactionRepository.countDistinctVehiclesByTransactionTimeBetween(startOfMonth, endOfMonth);
            
            // Calculate average transaction amount
            BigDecimal averageTransactionAmount = BigDecimal.ZERO;
            if (totalTransactions > 0) {
                averageTransactionAmount = totalRevenue.divide(BigDecimal.valueOf(totalTransactions), 2, java.math.RoundingMode.HALF_UP);
            }
            
            revenueData.put("report_month", startOfMonth.toLocalDate().withDayOfMonth(1).toString());
            revenueData.put("total_transactions", totalTransactions);
            revenueData.put("total_revenue", totalRevenue.toString());
            revenueData.put("unique_vehicles", uniqueVehicles);
            revenueData.put("average_transaction_amount", averageTransactionAmount.toString());
            revenueData.put("currency", "INR");
            revenueData.put("system_version", "1.0.0");
            revenueData.put("generated_at", LocalDateTime.now().toString());
            
            // Add daily breakdown
            Map<String, Object> dailyBreakdown = new HashMap<>();
            for (int day = 1; day <= startOfMonth.toLocalDate().lengthOfMonth(); day++) {
                LocalDateTime dayStart = startOfMonth.toLocalDate().withDayOfMonth(day).atStartOfDay();
                LocalDateTime dayEnd = dayStart.toLocalDate().atTime(23, 59, 59);
                
                Long dayTransactions = tollTransactionRepository.countByTransactionTimeBetween(dayStart, dayEnd);
                BigDecimal dayRevenue = tollTransactionRepository.sumAmountByTransactionTimeBetween(dayStart, dayEnd);
                
                if (dayRevenue == null) {
                    dayRevenue = BigDecimal.ZERO;
                }
                
                dailyBreakdown.put("day_" + day, Map.of(
                    "transactions", dayTransactions,
                    "revenue", dayRevenue.toString()
                ));
            }
            
            revenueData.put("daily_breakdown", dailyBreakdown);
            
        } catch (Exception e) {
            logger.error("Error gathering monthly revenue data", e);
            revenueData.put("error", "Failed to gather revenue data: " + e.getMessage());
        }
        
        return revenueData;
    }
}