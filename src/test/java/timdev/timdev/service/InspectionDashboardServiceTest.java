package timdev.timdev.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import timdev.timdev.dto.InspectionDashboardData;
import timdev.timdev.entity.Inspection;
import timdev.timdev.entity.TruckInspection;
import timdev.timdev.enums.InspectionExpiryAlert;
import timdev.timdev.enums.TruckSize;
import timdev.timdev.enums.TruckType;

class InspectionDashboardServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 7, 17);

    @Test
    void aggregatesCardsChartsAndUrgentQueueFromTheSameExpiryRules() {
        List<TruckInspection> trucks = List.of(
                truck(1L, "EXPIRED", TruckType.HEAD, TruckSize.BIG, TODAY.minusDays(1)),
                truck(2L, "ORANGE", TruckType.BODY, TruckSize.SMALL, TODAY.plusDays(8)),
                truck(3L, "YELLOW", TruckType.HEAD, TruckSize.SMALL, TODAY.plusDays(24)),
                truck(4L, "VALID", TruckType.BODY, TruckSize.BIG, TODAY.plusMonths(2)),
                truck(5L, "MISSING", TruckType.HEAD, TruckSize.BIG, null));
        InspectionDashboardService service = new InspectionDashboardService(null);

        InspectionDashboardData dashboard = service.buildDashboard(trucks, TODAY);

        assertThat(dashboard.totalTrucks()).isEqualTo(5);
        assertThat(dashboard.statusCounts()).containsExactly(1L, 1L, 1L, 1L, 1L);
        assertThat(dashboard.attentionCount()).isEqualTo(3);
        assertThat(dashboard.healthyPercentage()).isEqualTo(20);
        assertThat(dashboard.typeCounts()).containsExactly(3L, 2L);
        assertThat(dashboard.sizeCounts()).containsExactly(3L, 2L);
        assertThat(dashboard.urgentInspections())
                .extracting(item -> item.alert())
                .containsExactly(
                        InspectionExpiryAlert.EXPIRED,
                        InspectionExpiryAlert.DUE_WITHIN_10_DAYS,
                        InspectionExpiryAlert.DUE_WITHIN_ONE_MONTH);
    }

    @Test
    void handlesAnEmptyFleetWithoutDividingByZero() {
        InspectionDashboardService service = new InspectionDashboardService(null);

        InspectionDashboardData dashboard = service.buildDashboard(List.of(), TODAY);

        assertThat(dashboard.totalTrucks()).isZero();
        assertThat(dashboard.healthyPercentage()).isZero();
        assertThat(dashboard.urgentInspections()).isEmpty();
        assertThat(dashboard.monthlyCounts()).containsExactly(0L, 0L, 0L, 0L, 0L, 0L);
    }

    private TruckInspection truck(Long id, String plate, TruckType type, TruckSize size, LocalDate expiredDate) {
        TruckInspection truck = new TruckInspection();
        truck.setId(id);
        truck.setLicensePlate(plate);
        truck.setType(type);
        truck.setSize(size);
        if (expiredDate != null) {
            Inspection inspection = new Inspection();
            inspection.setExpiredDate(expiredDate);
            truck.setLastInspection(inspection);
        }
        return truck;
    }
}
