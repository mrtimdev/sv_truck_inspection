package timdev.timdev.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import timdev.timdev.dto.InspectionDashboardData;
import timdev.timdev.dto.UrgentInspectionItem;
import timdev.timdev.entity.Inspection;
import timdev.timdev.entity.TruckInspection;
import timdev.timdev.enums.InspectionExpiryAlert;
import timdev.timdev.enums.TruckSize;
import timdev.timdev.enums.TruckType;

@Service
public class InspectionDashboardService {

    private final TruckInspectionService truckInspectionService;

    public InspectionDashboardService(TruckInspectionService truckInspectionService) {
        this.truckInspectionService = truckInspectionService;
    }

    @Transactional(readOnly = true)
    public InspectionDashboardData getDashboard(LocalDate today) {
        return buildDashboard(truckInspectionService.getAll(), today);
    }

    InspectionDashboardData buildDashboard(List<TruckInspection> trucks, LocalDate today) {
        long expired = countByAlert(trucks, InspectionExpiryAlert.EXPIRED, today);
        long dueTenDays = countByAlert(trucks, InspectionExpiryAlert.DUE_WITHIN_10_DAYS, today);
        long dueOneMonth = countByAlert(trucks, InspectionExpiryAlert.DUE_WITHIN_ONE_MONTH, today);
        long valid = countByAlert(trucks, InspectionExpiryAlert.NORMAL, today);
        long noInspection = countByAlert(trucks, InspectionExpiryAlert.NO_EXPIRY_DATE, today);
        long attention = expired + dueTenDays + dueOneMonth;
        int healthyPercentage = trucks.isEmpty() ? 0 : (int) Math.round(valid * 100.0 / trucks.size());

        List<String> statusLabels = List.of(
                "Expired", "Due in 10 days", "Due in one month", "Valid", "No inspection");
        List<Long> statusCounts = List.of(expired, dueTenDays, dueOneMonth, valid, noInspection);

        List<String> monthlyLabels = new ArrayList<>();
        List<Long> monthlyCounts = new ArrayList<>();
        YearMonth currentMonth = YearMonth.from(today);
        DateTimeFormatter monthFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
        for (int offset = 0; offset < 6; offset++) {
            YearMonth month = currentMonth.plusMonths(offset);
            monthlyLabels.add(month.format(monthFormatter));
            monthlyCounts.add(trucks.stream()
                    .map(TruckInspection::getLastInspection)
                    .filter(inspection -> inspection != null && inspection.getExpiredDate() != null)
                    .filter(inspection -> YearMonth.from(inspection.getExpiredDate()).equals(month))
                    .count());
        }

        List<String> typeLabels = Arrays.stream(TruckType.values()).map(Enum::name).toList();
        List<Long> typeCounts = Arrays.stream(TruckType.values())
                .map(type -> trucks.stream().filter(truck -> type.equals(truck.getType())).count())
                .toList();
        List<String> sizeLabels = Arrays.stream(TruckSize.values()).map(Enum::name).toList();
        List<Long> sizeCounts = Arrays.stream(TruckSize.values())
                .map(size -> trucks.stream().filter(truck -> size.equals(truck.getSize())).count())
                .toList();

        List<UrgentInspectionItem> urgent = trucks.stream()
                .map(truck -> toUrgentItem(truck, today))
                .filter(item -> item != null && item.alert().getPriority() <= InspectionExpiryAlert.DUE_WITHIN_ONE_MONTH.getPriority())
                .sorted(Comparator.comparing(UrgentInspectionItem::expiredDate))
                .limit(12)
                .toList();

        return new InspectionDashboardData(
                trucks.size(), expired, dueTenDays, dueOneMonth, valid, noInspection,
                attention, healthyPercentage, statusLabels, statusCounts,
                monthlyLabels, monthlyCounts, typeLabels, typeCounts, sizeLabels, sizeCounts, urgent);
    }

    private long countByAlert(List<TruckInspection> trucks, InspectionExpiryAlert expected, LocalDate today) {
        return trucks.stream().filter(truck -> alertFor(truck, today) == expected).count();
    }

    private InspectionExpiryAlert alertFor(TruckInspection truck, LocalDate today) {
        Inspection inspection = truck.getLastInspection();
        return InspectionExpiryAlert.from(inspection == null ? null : inspection.getExpiredDate(), today);
    }

    private UrgentInspectionItem toUrgentItem(TruckInspection truck, LocalDate today) {
        Inspection inspection = truck.getLastInspection();
        if (inspection == null || inspection.getExpiredDate() == null) {
            return null;
        }
        return new UrgentInspectionItem(
                truck.getId(), truck.getLicensePlate(), truck.getType(), truck.getSize(),
                inspection.getExpiredDate(), ChronoUnit.DAYS.between(today, inspection.getExpiredDate()),
                InspectionExpiryAlert.from(inspection.getExpiredDate(), today));
    }
}
