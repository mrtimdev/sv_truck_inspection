package timdev.timdev.dto;

import java.util.List;

public record InspectionDashboardData(
        long totalTrucks,
        long expiredCount,
        long dueWithinTenDaysCount,
        long dueWithinOneMonthCount,
        long validCount,
        long noInspectionCount,
        long attentionCount,
        int healthyPercentage,
        List<String> statusLabels,
        List<Long> statusCounts,
        List<String> monthlyLabels,
        List<Long> monthlyCounts,
        List<String> typeLabels,
        List<Long> typeCounts,
        List<String> sizeLabels,
        List<Long> sizeCounts,
        List<UrgentInspectionItem> urgentInspections) {
}
