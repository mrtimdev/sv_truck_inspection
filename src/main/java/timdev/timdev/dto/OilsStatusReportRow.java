package timdev.timdev.dto;

import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.OilStatus;

/**
 * A single row in the Oils Status Report.
 * Holds per-truck computed state as-of a snapshot date (toDate).
 */
public class OilsStatusReportRow {

    private final Truck truck;
    private final TruckOilsReport lastOilsReport; // latest report as-of toDate (may be null)
    private final Double currentKmAsOf;           // truck.currentKm (not truck_distances)
    private final long reportCount;               // total reports recorded as-of toDate
    private final Double kmBalance;               // nextRange - currentKmAsOf
    private final OilStatus status;              // computed from kmBalance

    public OilsStatusReportRow(Truck truck, TruckOilsReport lastOilsReport, long reportCount) {
        this.truck = truck;
        this.lastOilsReport = lastOilsReport;
        this.currentKmAsOf = truck.getCurrentKm() != null ? truck.getCurrentKm() : 0.0;
        this.reportCount = reportCount;

        Double nextRange = lastOilsReport != null ? lastOilsReport.getNextRange() : null;
        this.kmBalance = truck.getKmOilsBalance(this.currentKmAsOf, nextRange);
        this.status = OilStatus.entryStatusForBalance(this.kmBalance);
    }

    // --- Accessors ---

    public Truck getTruck() {
        return truck;
    }

    public TruckOilsReport getLastOilsReport() {
        return lastOilsReport;
    }

    public Double getCurrentKmAsOf() {
        return currentKmAsOf;
    }

    public Double getKmBalance() {
        return kmBalance;
    }

    public long getReportCount() {
        return reportCount;
    }

    public OilStatus getStatus() {
        return status;
    }

    public boolean isHasReport() {
        return reportCount > 0;
    }

    // --- Format helpers ---

    public String getCurrentKmAsOfFormat() {
        return String.format("%,.2f km", currentKmAsOf);
    }

    public String getKmBalanceFormat() {
        if (kmBalance == null) return "—";
        return String.format("%,.2f km", kmBalance);
    }

    /**
     * Returns the Tailwind row-color classes matching the existing change/oils list page.
     * Red  → OVERDUE  (balance < 0)
     * Salmon → SCHEDULED (balance == 500)
     * Yellow → PENDING  (0 < balance < 500)
     * White → NOT_CHANGED (balance > 500)
     */
    public String getRowColorClass() {
        if (status == null) return "";
        return switch (status) {
            case OVERDUE   -> "bg-[#ff0000] text-white";
            case SCHEDULED -> "bg-[#E87A7AFF] text-white";
            case PENDING   -> "bg-yellow-500 text-white";
            default        -> "";
        };
    }

    /**
     * Returns a badge-style CSS class for the status pill.
     */
    public String getStatusBadgeClass() {
        if (status == null) return "bg-gray-100 text-gray-700";
        return switch (status) {
            case OVERDUE   -> "bg-red-100 text-red-800 border border-red-300";
            case SCHEDULED -> "bg-orange-100 text-orange-800 border border-orange-300";
            case PENDING   -> "bg-yellow-100 text-yellow-800 border border-yellow-300";
            default        -> "bg-gray-100 text-gray-700 border border-gray-300";
        };
    }
}
