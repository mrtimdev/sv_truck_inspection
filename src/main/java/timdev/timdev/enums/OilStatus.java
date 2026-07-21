package timdev.timdev.enums;

public enum OilStatus {
    PENDING,
    NOT_CHANGED,
    SCHEDULED,
    COMPLETED,
    OVERDUE;

    public static OilStatus entryStatusForBalance(Double remainingKm) {
        return entryStatusForBalance(remainingKm, 500.0);
    }

    public static OilStatus entryStatusForBalance(Double remainingKm, double scheduledThreshold) {
        if (remainingKm == null) {
            return NOT_CHANGED;
        }
        if (remainingKm < 0) {
            return OVERDUE;
        }
        if (Double.compare(remainingKm, scheduledThreshold) == 0) {
            return SCHEDULED;
        }
        if (remainingKm < scheduledThreshold) {
            return PENDING;
        }
        return NOT_CHANGED;
    }
}
