package timdev.timdev.dto;

import timdev.timdev.entity.Truck;

public class FatOilTruckStatusGroup {

    private final Long truckId;
    private final String licensePlate;
    private final String modelName;
    private final String groupName;
    private final String yearOfManufacture;
    private final String size;
    private final Double currentKm;
    private final Double fatsServiceKm;
    private final Double oilsServiceKm;
    private final FatsTruckStatusSummary fats;
    private final OilChangeTruckStatusSummary oils;

    public FatOilTruckStatusGroup(Truck truck, FatsTruckStatusSummary fats,
            OilChangeTruckStatusSummary oils) {
        this.truckId = truck.getId();
        this.licensePlate = truck.getLicensePlate();
        this.modelName = truck.getModelName();
        this.groupName = truck.getGroupName();
        this.yearOfManufacture = truck.getYearOfManufacture();
        this.size = truck.getSize() == null ? null : truck.getSize().name();
        this.currentKm = truck.getCurrentKm();
        this.fatsServiceKm = truck.getKmForFatsShoot();
        this.oilsServiceKm = truck.getKmForOilsChange();
        this.fats = fats == null ? new FatsTruckStatusSummary(truckId, licensePlate) : fats;
        this.oils = oils == null ? new OilChangeTruckStatusSummary(truckId, licensePlate) : oils;
    }

    public boolean hasStatus(String reportType, String status) {
        if (status == null || "ALL".equals(status)) {
            return true;
        }
        long fatsCount = statusCount(fats, status);
        long oilsCount = statusCount(oils, status);
        return switch (reportType) {
            case "FATS" -> fatsCount > 0;
            case "OILS" -> oilsCount > 0;
            default -> fatsCount + oilsCount > 0;
        };
    }

    private long statusCount(FatsTruckStatusSummary summary, String status) {
        return switch (status) {
            case "OVERDUE" -> summary.getOverdue();
            case "PENDING" -> summary.getPending();
            case "SCHEDULED" -> summary.getScheduled();
            case "NOT_CHANGED" -> summary.getNotChanged();
            case "UNKNOWN" -> summary.getUnknown();
            default -> summary.getTotal();
        };
    }

    private long statusCount(OilChangeTruckStatusSummary summary, String status) {
        return switch (status) {
            case "OVERDUE" -> summary.getOverdue();
            case "PENDING" -> summary.getPending();
            case "SCHEDULED" -> summary.getScheduled();
            case "NOT_CHANGED" -> summary.getNotChanged();
            case "UNKNOWN" -> summary.getUnknown();
            default -> summary.getTotal();
        };
    }

    public Long getTruckId() { return truckId; }
    public String getLicensePlate() { return licensePlate; }
    public String getModelName() { return modelName; }
    public String getGroupName() { return groupName; }
    public String getYearOfManufacture() { return yearOfManufacture; }
    public String getSize() { return size; }
    public Double getCurrentKm() { return currentKm; }
    public Double getFatsServiceKm() { return fatsServiceKm; }
    public Double getOilsServiceKm() { return oilsServiceKm; }
    public FatsTruckStatusSummary getFats() { return fats; }
    public OilChangeTruckStatusSummary getOils() { return oils; }
}
