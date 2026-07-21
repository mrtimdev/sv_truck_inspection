package timdev.timdev.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import lombok.AllArgsConstructor;
import timdev.timdev.dto.FatOilDistanceStatusRow;
import timdev.timdev.dto.FatOilDistanceStatusRow.MaintenanceSnapshot;
import timdev.timdev.dto.FatOilDistanceStatusSummary;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.MaintenanceDistanceStatus;
import timdev.timdev.repository.TruckDistanceRepository;
import timdev.timdev.repository.TruckFatsReportRepository;
import timdev.timdev.repository.TruckOilsReportRepository;

@Service
@AllArgsConstructor
public class FatOilDistanceStatusReportService {

    private final TruckService truckService;
    private final TruckDistanceRepository distanceRepository;
    private final TruckFatsReportRepository fatsReportRepository;
    private final TruckOilsReportRepository oilsReportRepository;

    public FatOilDistanceStatusSummary build(Long truckId, LocalDate fromDate, LocalDate toDate) {
        Map<Long, Double> distances = new HashMap<>();
        for (Object[] row : distanceRepository.sumDistanceByTruckAsOf(truckId, toDate)) {
            distances.put(((Number) row[0]).longValue(), ((Number) row[1]).doubleValue());
        }

        Map<Long, TruckFatsReport> latestFats = new HashMap<>();
        fatsReportRepository.findLatestByTruckAsOf(truckId, toDate)
                .forEach(report -> latestFats.put(report.getTruck().getId(), report));

        Map<Long, TruckOilsReport> latestOils = new HashMap<>();
        oilsReportRepository.findLatestByTruckAsOf(truckId, toDate)
                .forEach(report -> latestOils.put(report.getTruck().getId(), report));

        Set<Long> fatsCompleted = new HashSet<>(
                fatsReportRepository.findCompletedTruckIdsBetween(truckId, fromDate, toDate));
        Set<Long> oilsCompleted = new HashSet<>(
                oilsReportRepository.findCompletedTruckIdsBetween(truckId, fromDate, toDate));

        List<Truck> trucks;
        if (truckId == null) {
            trucks = truckService.getTrucksRequiringFatAndOil();
        } else {
            trucks = truckService.findById(truckId)
                    .filter(Truck::isRequiredFatOil)
                    .map(List::of)
                    .orElseGet(List::of);
        }
        trucks = new ArrayList<>(trucks);
        trucks.sort(Comparator.comparing(Truck::getLicensePlate,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        List<FatOilDistanceStatusRow> rows = new ArrayList<>();
        for (Truck truck : trucks) {
            double distance = round(distances.getOrDefault(truck.getId(), 0.0));
            TruckFatsReport fatsReport = latestFats.get(truck.getId());
            TruckOilsReport oilsReport = latestOils.get(truck.getId());

            Double fatsReportTarget = fatsReport == null ? null : fatsReport.getNextRange();
            Double oilsReportTarget = oilsReport == null ? null : oilsReport.getNextRange();
            Double fatsTarget = targetKm(fatsReportTarget, truck.getKmForFatsShoot());
            Double oilsTarget = targetKm(oilsReportTarget, truck.getKmForOilsChange());
            Double fatsBalance = truck.getKmFatsBalance(distance, fatsReportTarget);
            Double oilsBalance = truck.getKmOilsBalance(distance, oilsReportTarget);

            MaintenanceSnapshot fats = snapshot(fatsTarget, fatsBalance,
                    fatsThreshold(truck), fatsReport == null ? null : fatsReport.getDate(),
                    fatsCompleted.contains(truck.getId()));
            MaintenanceSnapshot oils = snapshot(oilsTarget, oilsBalance, 500.0,
                    oilsReport == null ? null : oilsReport.getDate(),
                    oilsCompleted.contains(truck.getId()));
            rows.add(new FatOilDistanceStatusRow(truck, distance, fats, oils));
        }
        return new FatOilDistanceStatusSummary(rows);
    }

    private MaintenanceSnapshot snapshot(Double target, Double balance, double nearDueThreshold,
            LocalDate lastCompletedDate, boolean completedInPeriod) {
        if (target == null) {
            return new MaintenanceSnapshot(null, null, MaintenanceDistanceStatus.NO_TARGET,
                    lastCompletedDate, completedInPeriod);
        }
        double roundedBalance = round(balance);
        MaintenanceDistanceStatus status;
        if (roundedBalance <= 0) {
            status = MaintenanceDistanceStatus.DUE;
        } else if (roundedBalance <= nearDueThreshold) {
            status = MaintenanceDistanceStatus.NEAR_DUE;
        } else {
            status = MaintenanceDistanceStatus.REMAINING;
        }
        return new MaintenanceSnapshot(round(target), roundedBalance, status, lastCompletedDate, completedInPeriod);
    }

    private Double targetKm(Double reportTarget, Double initialTarget) {
        if (reportTarget != null && reportTarget > 0) return reportTarget;
        return initialTarget != null && initialTarget > 0 ? initialTarget : null;
    }

    private double fatsThreshold(Truck truck) {
        Double serviceKm = truck.getKmForFatsShoot();
        if (serviceKm != null && (Double.compare(serviceKm, 2500.0) == 0
                || Double.compare(serviceKm, 3500.0) == 0)) {
            return 200.0;
        }
        return 500.0;
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
