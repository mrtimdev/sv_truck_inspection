package timdev.timdev.enums;

import java.time.LocalDate;

public enum InspectionExpiryAlert {
    EXPIRED(0),
    DUE_WITHIN_10_DAYS(1),
    DUE_WITHIN_ONE_MONTH(2),
    NORMAL(3),
    NO_EXPIRY_DATE(4);

    private final int priority;

    InspectionExpiryAlert(int priority) {
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }

    public static InspectionExpiryAlert from(LocalDate expiredDate, LocalDate today) {
        if (expiredDate == null) {
            return NO_EXPIRY_DATE;
        }
        if (!expiredDate.isAfter(today)) {
            return EXPIRED;
        }
        if (!expiredDate.isAfter(today.plusDays(10))) {
            return DUE_WITHIN_10_DAYS;
        }
        if (!expiredDate.isAfter(today.plusMonths(1))) {
            return DUE_WITHIN_ONE_MONTH;
        }
        return NORMAL;
    }
}
