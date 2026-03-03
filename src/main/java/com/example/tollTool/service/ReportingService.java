package com.example.tollTool.service;

import com.example.tollTool.dto.TollReportRequest;
import com.example.tollTool.dto.TollReportResponse;
import com.example.tollTool.dto.RevenueMetricsResponse;
import com.example.tollTool.entity.TollTransaction;
import com.example.tollTool.entity.TollZone;
import com.example.tollTool.entity.PaymentStatus;
import com.example.tollTool.repository.TollTransactionRepository;
import com.example.tollTool.repository.TollZoneRepository;
import com.example.tollTool.repository.FraudAlertRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for generating toll collection reports and analytics
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReportingService {

    private final TollTransactionRepository tollTransactionRepository;
    private final TollZoneRepository tollZoneRepository;
    private final FraudAlertRepository fraudAlertRepository;

    /**
     * Generate comprehensive toll report based on request parameters
     */
    public TollReportResponse generateReport(TollReportRequest request) {
        log.info("Generating report: type={}, period={} to {}", 
                request.getReportType(), request.getStartDate(), request.getEndDate());

        TollReportResponse.TollReportResponseBuilder responseBuilder = TollReportResponse.builder()
                .reportType(request.getReportType())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .generatedAt(LocalDateTime.now());

        // Get base transaction data
        List<TollTransaction> transactions = getFilteredTransactions(request);
        
        // Calculate summary statistics
        calculateSummaryStatistics(responseBuilder, transactions);
        
        // Generate detailed reports based on type
        switch (request.getReportType().toUpperCase()) {
            case "REVENUE":
                generateRevenueReport(responseBuilder, request, transactions);
                break;
            case "TRAFFIC":
                generateTrafficReport(responseBuilder, request, transactions);
                break;
            case "FRAUD":
                generateFraudReport(responseBuilder, request);
                break;
            case "SUMMARY":
            default:
                generateSummaryReport(responseBuilder, request, transactions);
                break;
        }

        return responseBuilder.build();
    }

    /**
     * Get revenue metrics for dashboard
     */
    public RevenueMetricsResponse getRevenueMetrics() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = now.truncatedTo(ChronoUnit.DAYS);
        LocalDateTime startOfWeek = now.minusDays(now.getDayOfWeek().getValue() - 1).truncatedTo(ChronoUnit.DAYS);
        LocalDateTime startOfMonth = now.withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS);

        return RevenueMetricsResponse.builder()
                .totalRevenueToday(tollTransactionRepository.calculateTotalRevenue(startOfDay, now))
                .totalRevenueThisWeek(tollTransactionRepository.calculateTotalRevenue(startOfWeek, now))
                .totalRevenueThisMonth(tollTransactionRepository.calculateTotalRevenue(startOfMonth, now))
                .averageTransactionValue(calculateAverageTransactionValue(startOfDay, now))
                .totalTransactionsToday(tollTransactionRepository.countTransactionsBetween(startOfDay, now))
                .revenueByZone(tollTransactionRepository.getRevenueByZone(startOfDay, now))
                .hourlyTrend(tollTransactionRepository.getHourlyRevenueTrend(startOfDay, now))
                .projectedDailyRevenue(calculateProjectedDailyRevenue(startOfDay, now))
                .growthRate(calculateGrowthRate(startOfDay))
                .timestamp(now)
                .build();
    }

    /**
     * Export report data in specified format
     */
    public byte[] exportReport(TollReportRequest request) {
        TollReportResponse report = generateReport(request);
        
        switch (request.getFormat().toUpperCase()) {
            case "CSV":
                return exportToCsv(report);
            case "PDF":
                return exportToPdf(report);
            case "JSON":
            default:
                return exportToJson(report);
        }
    }

    /**
     * Get configurable dashboard widget data
     */
    public Map<String, Object> getDashboardWidgetData(String widgetType, Map<String, String> parameters) {
        Map<String, Object> widgetData = new HashMap<>();
        LocalDateTime now = LocalDateTime.now();
        
        switch (widgetType.toUpperCase()) {
            case "REVENUE_SUMMARY":
                widgetData.put("data", getRevenueSummaryWidget(parameters));
                break;
            case "TRAFFIC_VOLUME":
                widgetData.put("data", getTrafficVolumeWidget(parameters));
                break;
            case "TOP_ZONES":
                widgetData.put("data", getTopZonesWidget(parameters));
                break;
            case "FRAUD_ALERTS":
                widgetData.put("data", getFraudAlertsWidget(parameters));
                break;
            case "PAYMENT_STATUS":
                widgetData.put("data", getPaymentStatusWidget(parameters));
                break;
            default:
                widgetData.put("error", "Unknown widget type: " + widgetType);
        }
        
        widgetData.put("timestamp", now);
        widgetData.put("widgetType", widgetType);
        
        return widgetData;
    }

    private List<TollTransaction> getFilteredTransactions(TollReportRequest request) {
        List<TollTransaction> transactions = tollTransactionRepository.findTransactionsBetween(
                request.getStartDate(), request.getEndDate());

        if (request.getVehicleIds() != null && !request.getVehicleIds().isEmpty()) {
            transactions = transactions.stream()
                    .filter(t -> request.getVehicleIds().contains(t.getVehicleId()))
                    .collect(Collectors.toList());
        }

        if (request.getTollZoneIds() != null && !request.getTollZoneIds().isEmpty()) {
            transactions = transactions.stream()
                    .filter(t -> request.getTollZoneIds().contains(t.getTollZoneId()))
                    .collect(Collectors.toList());
        }

        return transactions;
    }

    private void calculateSummaryStatistics(TollReportResponse.TollReportResponseBuilder builder, 
                                          List<TollTransaction> transactions) {
        List<TollTransaction> completedTransactions = transactions.stream()
                .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
                .collect(Collectors.toList());

        BigDecimal totalRevenue = completedTransactions.stream()
                .map(TollTransaction::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalDistance = completedTransactions.stream()
                .map(TollTransaction::getDistanceKm)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Set<String> uniqueVehicles = transactions.stream()
                .map(TollTransaction::getVehicleId)
                .collect(Collectors.toSet());

        Set<UUID> activeTollZones = transactions.stream()
                .map(TollTransaction::getTollZoneId)
                .collect(Collectors.toSet());

        builder.totalRevenue(totalRevenue)
               .totalDistance(totalDistance)
               .totalTransactions(transactions.size())
               .uniqueVehicles(uniqueVehicles.size())
               .activeTollZones(activeTollZones.size());
    }

    private void generateRevenueReport(TollReportResponse.TollReportResponseBuilder builder, 
                                     TollReportRequest request, List<TollTransaction> transactions) {
        // Revenue by period
        List<TollReportResponse.RevenueByPeriod> revenueByPeriod = calculateRevenueByPeriod(
                transactions, request.getGroupBy());
        builder.revenueByPeriod(revenueByPeriod);

        // Revenue by zone
        List<TollReportResponse.RevenueByZone> revenueByZone = calculateRevenueByZone(transactions);
        builder.revenueByZone(revenueByZone);
    }

    private void generateTrafficReport(TollReportResponse.TollReportResponseBuilder builder, 
                                     TollReportRequest request, List<TollTransaction> transactions) {
        List<TollReportResponse.TrafficByZone> trafficByZone = calculateTrafficByZone(transactions);
        builder.trafficByZone(trafficByZone);
    }

    private void generateFraudReport(TollReportResponse.TollReportResponseBuilder builder, 
                                   TollReportRequest request) {
        List<TollReportResponse.FraudStatistics> fraudStats = calculateFraudStatistics(
                request.getStartDate(), request.getEndDate());
        builder.fraudStatistics(fraudStats);
    }

    private void generateSummaryReport(TollReportResponse.TollReportResponseBuilder builder, 
                                     TollReportRequest request, List<TollTransaction> transactions) {
        // Include all report types for summary
        generateRevenueReport(builder, request, transactions);
        generateTrafficReport(builder, request, transactions);
        generateFraudReport(builder, request);
    }

    private List<TollReportResponse.RevenueByPeriod> calculateRevenueByPeriod(
            List<TollTransaction> transactions, String groupBy) {
        Map<String, List<TollTransaction>> groupedTransactions = new HashMap<>();
        DateTimeFormatter formatter;

        switch (groupBy != null ? groupBy.toUpperCase() : "DAY") {
            case "WEEK":
                formatter = DateTimeFormatter.ofPattern("yyyy-'W'ww");
                break;
            case "MONTH":
                formatter = DateTimeFormatter.ofPattern("yyyy-MM");
                break;
            case "DAY":
            default:
                formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
                break;
        }

        for (TollTransaction transaction : transactions) {
            if (transaction.getPaymentStatus() == PaymentStatus.COMPLETED) {
                String period = transaction.getTransactionTime().format(formatter);
                groupedTransactions.computeIfAbsent(period, k -> new ArrayList<>()).add(transaction);
            }
        }

        return groupedTransactions.entrySet().stream()
                .map(entry -> {
                    List<TollTransaction> periodTransactions = entry.getValue();
                    BigDecimal revenue = periodTransactions.stream()
                            .map(TollTransaction::getTotalAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal averageAmount = revenue.divide(
                            BigDecimal.valueOf(periodTransactions.size()), 2, RoundingMode.HALF_UP);

                    return TollReportResponse.RevenueByPeriod.builder()
                            .period(entry.getKey())
                            .revenue(revenue)
                            .transactionCount(periodTransactions.size())
                            .averageAmount(averageAmount)
                            .build();
                })
                .sorted(Comparator.comparing(TollReportResponse.RevenueByPeriod::getPeriod))
                .collect(Collectors.toList());
    }

    private List<TollReportResponse.RevenueByZone> calculateRevenueByZone(List<TollTransaction> transactions) {
        Map<UUID, List<TollTransaction>> transactionsByZone = transactions.stream()
                .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
                .collect(Collectors.groupingBy(TollTransaction::getTollZoneId));

        Map<UUID, TollZone> tollZones = tollZoneRepository.findAll().stream()
                .collect(Collectors.toMap(TollZone::getZoneId, zone -> zone));

        return transactionsByZone.entrySet().stream()
                .map(entry -> {
                    UUID zoneId = entry.getKey();
                    List<TollTransaction> zoneTransactions = entry.getValue();
                    TollZone zone = tollZones.get(zoneId);

                    BigDecimal revenue = zoneTransactions.stream()
                            .map(TollTransaction::getTotalAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal totalDistance = zoneTransactions.stream()
                            .map(TollTransaction::getDistanceKm)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal averageAmount = revenue.divide(
                            BigDecimal.valueOf(zoneTransactions.size()), 2, RoundingMode.HALF_UP);

                    return TollReportResponse.RevenueByZone.builder()
                            .zoneId(zoneId.toString())
                            .zoneName(zone != null ? zone.getZoneName() : "Unknown Zone")
                            .revenue(revenue)
                            .transactionCount(zoneTransactions.size())
                            .averageAmount(averageAmount)
                            .totalDistance(totalDistance)
                            .build();
                })
                .sorted(Comparator.comparing(TollReportResponse.RevenueByZone::getRevenue).reversed())
                .collect(Collectors.toList());
    }

    private List<TollReportResponse.TrafficByZone> calculateTrafficByZone(List<TollTransaction> transactions) {
        Map<UUID, List<TollTransaction>> transactionsByZone = transactions.stream()
                .collect(Collectors.groupingBy(TollTransaction::getTollZoneId));

        Map<UUID, TollZone> tollZones = tollZoneRepository.findAll().stream()
                .collect(Collectors.toMap(TollZone::getZoneId, zone -> zone));

        return transactionsByZone.entrySet().stream()
                .map(entry -> {
                    UUID zoneId = entry.getKey();
                    List<TollTransaction> zoneTransactions = entry.getValue();
                    TollZone zone = tollZones.get(zoneId);

                    Set<String> uniqueVehicles = zoneTransactions.stream()
                            .map(TollTransaction::getVehicleId)
                            .collect(Collectors.toSet());

                    BigDecimal averageDistance = zoneTransactions.stream()
                            .map(TollTransaction::getDistanceKm)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .divide(BigDecimal.valueOf(zoneTransactions.size()), 2, RoundingMode.HALF_UP);

                    BigDecimal averageMultiplier = zoneTransactions.stream()
                            .map(TollTransaction::getDynamicMultiplier)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .divide(BigDecimal.valueOf(zoneTransactions.size()), 2, RoundingMode.HALF_UP);

                    return TollReportResponse.TrafficByZone.builder()
                            .zoneId(zoneId.toString())
                            .zoneName(zone != null ? zone.getZoneName() : "Unknown Zone")
                            .vehicleCount(uniqueVehicles.size())
                            .transactionCount(zoneTransactions.size())
                            .averageDistance(averageDistance)
                            .peakHourMultiplier(averageMultiplier)
                            .build();
                })
                .sorted(Comparator.comparing(TollReportResponse.TrafficByZone::getVehicleCount).reversed())
                .collect(Collectors.toList());
    }

    private List<TollReportResponse.FraudStatistics> calculateFraudStatistics(
            LocalDateTime startDate, LocalDateTime endDate) {
        // This would integrate with fraud detection service
        // For now, return basic fraud statistics
        List<TollTransaction> suspiciousTransactions = tollTransactionRepository
                .findHighFraudRiskTransactions(BigDecimal.valueOf(0.5));

        Map<String, List<TollTransaction>> fraudByCategory = suspiciousTransactions.stream()
                .filter(t -> t.getTransactionTime().isAfter(startDate) && t.getTransactionTime().isBefore(endDate))
                .collect(Collectors.groupingBy(t -> {
                    if (t.getFraudScore().compareTo(BigDecimal.valueOf(0.8)) >= 0) return "HIGH_RISK";
                    if (t.getFraudScore().compareTo(BigDecimal.valueOf(0.6)) >= 0) return "MEDIUM_RISK";
                    return "LOW_RISK";
                }));

        return fraudByCategory.entrySet().stream()
                .map(entry -> {
                    List<TollTransaction> categoryTransactions = entry.getValue();
                    BigDecimal averageFraudScore = categoryTransactions.stream()
                            .map(TollTransaction::getFraudScore)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            .divide(BigDecimal.valueOf(categoryTransactions.size()), 2, RoundingMode.HALF_UP);

                    long blockedTransactions = categoryTransactions.stream()
                            .filter(t -> t.getPaymentStatus() == PaymentStatus.FAILED)
                            .count();

                    BigDecimal potentialLoss = categoryTransactions.stream()
                            .filter(t -> t.getPaymentStatus() == PaymentStatus.FAILED)
                            .map(TollTransaction::getTotalAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    return TollReportResponse.FraudStatistics.builder()
                            .category(entry.getKey())
                            .suspiciousTransactions(categoryTransactions.size())
                            .averageFraudScore(averageFraudScore)
                            .blockedTransactions(blockedTransactions)
                            .potentialLoss(potentialLoss)
                            .build();
                })
                .collect(Collectors.toList());
    }

    private BigDecimal calculateAverageTransactionValue(LocalDateTime startDate, LocalDateTime endDate) {
        List<TollTransaction> transactions = tollTransactionRepository.findTransactionsBetween(startDate, endDate);
        List<TollTransaction> completedTransactions = transactions.stream()
                .filter(t -> t.getPaymentStatus() == PaymentStatus.COMPLETED)
                .collect(Collectors.toList());

        if (completedTransactions.isEmpty()) {
            return BigDecimal.ZERO;
        }

        BigDecimal totalRevenue = completedTransactions.stream()
                .map(TollTransaction::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return totalRevenue.divide(BigDecimal.valueOf(completedTransactions.size()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateProjectedDailyRevenue(LocalDateTime startOfDay, LocalDateTime now) {
        BigDecimal currentRevenue = tollTransactionRepository.calculateTotalRevenue(startOfDay, now);
        long minutesElapsed = ChronoUnit.MINUTES.between(startOfDay, now);
        
        if (minutesElapsed == 0) {
            return currentRevenue;
        }
        
        // Project based on current rate
        double dailyMultiplier = 1440.0 / minutesElapsed; // 1440 minutes in a day
        return currentRevenue.multiply(BigDecimal.valueOf(dailyMultiplier));
    }

    private Double calculateGrowthRate(LocalDateTime startOfDay) {
        LocalDateTime yesterdayStart = startOfDay.minusDays(1);
        LocalDateTime yesterdayEnd = startOfDay;
        
        BigDecimal todayRevenue = tollTransactionRepository.calculateTotalRevenue(startOfDay, LocalDateTime.now());
        BigDecimal yesterdayRevenue = tollTransactionRepository.calculateTotalRevenue(yesterdayStart, yesterdayEnd);
        
        if (yesterdayRevenue.compareTo(BigDecimal.ZERO) == 0) {
            return 0.0;
        }
        
        return todayRevenue.subtract(yesterdayRevenue)
                .divide(yesterdayRevenue, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .doubleValue();
    }

    // Widget data methods
    private Map<String, Object> getRevenueSummaryWidget(Map<String, String> parameters) {
        RevenueMetricsResponse metrics = getRevenueMetrics();
        Map<String, Object> data = new HashMap<>();
        data.put("todayRevenue", metrics.getTotalRevenueToday());
        data.put("weekRevenue", metrics.getTotalRevenueThisWeek());
        data.put("monthRevenue", metrics.getTotalRevenueThisMonth());
        data.put("averageTransaction", metrics.getAverageTransactionValue());
        data.put("growthRate", metrics.getGrowthRate());
        return data;
    }

    private Map<String, Object> getTrafficVolumeWidget(Map<String, String> parameters) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = now.truncatedTo(ChronoUnit.DAYS);
        
        Map<String, Object> data = new HashMap<>();
        data.put("todayTransactions", tollTransactionRepository.countTransactionsBetween(startOfDay, now));
        data.put("hourlyTrend", tollTransactionRepository.getHourlyRevenueTrend(startOfDay, now));
        return data;
    }

    private Map<String, Object> getTopZonesWidget(Map<String, String> parameters) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = now.truncatedTo(ChronoUnit.DAYS);
        
        Map<String, Object> data = new HashMap<>();
        data.put("revenueByZone", tollTransactionRepository.getRevenueByZone(startOfDay, now));
        return data;
    }

    private Map<String, Object> getFraudAlertsWidget(Map<String, String> parameters) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = now.truncatedTo(ChronoUnit.DAYS);
        
        List<TollTransaction> suspiciousTransactions = tollTransactionRepository
                .findHighFraudRiskTransactions(BigDecimal.valueOf(0.7));
        
        long todaySuspicious = suspiciousTransactions.stream()
                .filter(t -> t.getTransactionTime().isAfter(startOfDay))
                .count();
        
        Map<String, Object> data = new HashMap<>();
        data.put("suspiciousTransactionsToday", todaySuspicious);
        data.put("totalSuspicious", suspiciousTransactions.size());
        return data;
    }

    private Map<String, Object> getPaymentStatusWidget(Map<String, String> parameters) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = now.truncatedTo(ChronoUnit.DAYS);
        
        Map<String, Object> data = new HashMap<>();
        data.put("completed", tollTransactionRepository.countByPaymentStatusAndCreatedAtAfter(PaymentStatus.COMPLETED, startOfDay));
        data.put("pending", tollTransactionRepository.countByPaymentStatusAndCreatedAtAfter(PaymentStatus.PENDING, startOfDay));
        data.put("failed", tollTransactionRepository.countByPaymentStatusAndCreatedAtAfter(PaymentStatus.FAILED, startOfDay));
        return data;
    }

    // Export methods
    private byte[] exportToCsv(TollReportResponse report) {
        // Implement CSV export logic
        StringBuilder csv = new StringBuilder();
        csv.append("Report Type,").append(report.getReportType()).append("\n");
        csv.append("Period,").append(report.getStartDate()).append(" to ").append(report.getEndDate()).append("\n");
        csv.append("Generated At,").append(report.getGeneratedAt()).append("\n\n");
        
        csv.append("Summary Statistics\n");
        csv.append("Total Revenue,").append(report.getTotalRevenue()).append("\n");
        csv.append("Total Transactions,").append(report.getTotalTransactions()).append("\n");
        csv.append("Unique Vehicles,").append(report.getUniqueVehicles()).append("\n");
        csv.append("Active Toll Zones,").append(report.getActiveTollZones()).append("\n\n");
        
        if (report.getRevenueByZone() != null) {
            csv.append("Revenue by Zone\n");
            csv.append("Zone Name,Revenue,Transaction Count,Average Amount\n");
            for (TollReportResponse.RevenueByZone zone : report.getRevenueByZone()) {
                csv.append(zone.getZoneName()).append(",")
                   .append(zone.getRevenue()).append(",")
                   .append(zone.getTransactionCount()).append(",")
                   .append(zone.getAverageAmount()).append("\n");
            }
        }
        
        return csv.toString().getBytes();
    }

    private byte[] exportToPdf(TollReportResponse report) {
        // For now, return JSON as bytes - in real implementation, use PDF library like iText
        return exportToJson(report);
    }

    private byte[] exportToJson(TollReportResponse report) {
        try {
            // Use Jackson ObjectMapper to convert to JSON
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            mapper.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
            return mapper.writeValueAsBytes(report);
        } catch (Exception e) {
            log.error("Error exporting report to JSON", e);
            return "Error exporting report".getBytes();
        }
    }
}