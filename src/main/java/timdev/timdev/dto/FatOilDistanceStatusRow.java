package timdev.timdev.dto;

import java.time.LocalDate;

import timdev.timdev.entity.Truck;
import timdev.timdev.enums.MaintenanceDistanceStatus;

public class FatOilDistanceStatusRow {

    private final Long truckId;
    private final String licensePlate;
    private final String modelName;
    private final String groupName;
    private final Double distanceAsOfDate;
    private final MaintenanceSnapshot fats;
    private final MaintenanceSnapshot oils;

    public FatOilDistanceStatusRow(Truck truck, Double distanceAsOfDate,
            MaintenanceSnapshot fats, MaintenanceSnapshot oils) {
        this.truckId = truck.getId();
        this.licensePlate = truck.getLicensePlate();
        this.modelName = truck.getModelName();
        this.groupName = truck.getGroupName();
        this.distanceAsOfDate = distanceAsOfDate;
        this.fats = fats;
        this.oils = oils;
    }

    public boolean matches(String reportType, MaintenanceDistanceStatus status) {
        if (status == null) return true;
        return switch (reportType) {
            case "FATS" -> fats.getStatus() == status;
            case "OILS" -> oils.getStatus() == status;
            default -> fats.getStatus() == status || oils.getStatus() == status;
        };
    }

    public Long getTruckId() { return truckId; }
    public String getLicensePlate() { return licensePlate; }
    public String getModelName() { return modelName; }
    public String getGroupName() { return groupName; }
    public Double getDistanceAsOfDate() { return distanceAsOfDate; }
    public MaintenanceSnapshot getFats() { return fats; }
    public MaintenanceSnapshot getOils() { return oils; }

    public static class MaintenanceSnapshot {
        private final Double targetKm;
        private final Double balanceKm;
        private final MaintenanceDistanceStatus status;
        private final LocalDate lastCompletedDate;
        private final boolean completedInPeriod;

        public MaintenanceSnapshot(Double targetKm, Double balanceKm,
                MaintenanceDistanceStatus status, LocalDate lastCompletedDate,
                boolean completedInPeriod) {
            this.targetKm = targetKm;
            this.balanceKm = balanceKm;
            this.status = status;
            this.lastCompletedDate = lastCompletedDate;
            this.completedInPeriod = completedInPeriod;
        }

        public Double getTargetKm() { return targetKm; }
        public Double getBalanceKm() { return balanceKm; }
        public MaintenanceDistanceStatus getStatus() { return status; }
        public LocalDate getLastCompletedDate() { return lastCompletedDate; }
        public boolean isCompletedInPeriod() { return completedInPeriod; }
    }
}
