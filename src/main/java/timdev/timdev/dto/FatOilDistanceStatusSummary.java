package timdev.timdev.dto;

import java.util.List;

import timdev.timdev.enums.MaintenanceDistanceStatus;

public class FatOilDistanceStatusSummary {

    private final List<FatOilDistanceStatusRow> rows;
    private final long fatsDue;
    private final long fatsCompleted;
    private final long oilsDue;
    private final long oilsCompleted;

    public FatOilDistanceStatusSummary(List<FatOilDistanceStatusRow> rows) {
        this.rows = List.copyOf(rows);
        this.fatsDue = rows.stream().filter(row -> row.getFats().getStatus() == MaintenanceDistanceStatus.DUE).count();
        this.fatsCompleted = rows.stream().filter(row -> row.getFats().isCompletedInPeriod()).count();
        this.oilsDue = rows.stream().filter(row -> row.getOils().getStatus() == MaintenanceDistanceStatus.DUE).count();
        this.oilsCompleted = rows.stream().filter(row -> row.getOils().isCompletedInPeriod()).count();
    }

    public List<FatOilDistanceStatusRow> getRows() { return rows; }
    public long getFatsDue() { return fatsDue; }
    public long getFatsCompleted() { return fatsCompleted; }
    public long getOilsDue() { return oilsDue; }
    public long getOilsCompleted() { return oilsCompleted; }
}
