package timdev.timdev.dto;

import timdev.timdev.enums.OilStatus;

public class OilChangeTruckStatusSummary {

    private final Long truckId;
    private final String licensePlate;
    private long overdue;
    private long pending;
    private long scheduled;
    private long notChanged;
    private long unknown;

    public OilChangeTruckStatusSummary(Long truckId, String licensePlate) {
        this.truckId = truckId;
        this.licensePlate = licensePlate;
    }

    public void add(OilStatus status, long count) {
        if (status == null) {
            unknown += count;
            return;
        }
        switch (status) {
            case OVERDUE -> overdue += count;
            case PENDING -> pending += count;
            case SCHEDULED -> scheduled += count;
            case NOT_CHANGED -> notChanged += count;
            default -> unknown += count;
        }
    }

    public Long getTruckId() {
        return truckId;
    }

    public String getLicensePlate() {
        return licensePlate;
    }

    public long getOverdue() {
        return overdue;
    }

    public long getPending() {
        return pending;
    }

    public long getScheduled() {
        return scheduled;
    }

    public long getNotChanged() {
        return notChanged;
    }

    public long getUnknown() {
        return unknown;
    }

    public long getTotal() {
        return overdue + pending + scheduled + notChanged + unknown;
    }
}
