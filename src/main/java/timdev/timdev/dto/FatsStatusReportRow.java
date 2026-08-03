package timdev.timdev.dto;

import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.enums.OilStatus;

public class FatsStatusReportRow {
    private final Truck truck;
    private final TruckFatsReport lastFatsReport;
    private final Double currentKm;
    private final long reportCount;
    private final Double kmBalance;
    private final OilStatus status;

    public FatsStatusReportRow(Truck truck, TruckFatsReport lastFatsReport, long reportCount) {
        this.truck = truck;
        this.lastFatsReport = lastFatsReport;
        this.currentKm = truck.getCurrentKm() != null ? truck.getCurrentKm() : 0.0;
        this.reportCount = reportCount;
        Double nextRange = lastFatsReport != null ? lastFatsReport.getNextRange() : null;
        this.kmBalance = truck.getKmFatsBalance(currentKm, nextRange);
        this.status = OilStatus.entryStatusForBalance(kmBalance);
    }

    public Truck getTruck() { return truck; }
    public TruckFatsReport getLastFatsReport() { return lastFatsReport; }
    public Double getCurrentKm() { return currentKm; }
    public long getReportCount() { return reportCount; }
    public Double getKmBalance() { return kmBalance; }
    public OilStatus getStatus() { return status; }
    public boolean isHasReport() { return reportCount > 0; }
    public String getCurrentKmFormat() { return String.format("%,.2f km", currentKm); }
    public String getKmBalanceFormat() { return kmBalance == null ? "—" : String.format("%,.2f km", kmBalance); }
}
