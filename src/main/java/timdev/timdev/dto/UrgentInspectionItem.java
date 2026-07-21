package timdev.timdev.dto;

import java.time.LocalDate;

import timdev.timdev.enums.InspectionExpiryAlert;
import timdev.timdev.enums.TruckSize;
import timdev.timdev.enums.TruckType;

public record UrgentInspectionItem(
        Long truckId,
        String licensePlate,
        TruckType type,
        TruckSize size,
        LocalDate expiredDate,
        long daysRemaining,
        InspectionExpiryAlert alert) {

    public String statusLabel() {
        return switch (alert) {
            case EXPIRED -> "Expired";
            case DUE_WITHIN_10_DAYS -> "Due within 10 days";
            case DUE_WITHIN_ONE_MONTH -> "Due within one month";
            case NORMAL -> "Valid";
            case NO_EXPIRY_DATE -> "No expiry date";
        };
    }

    public String badgeClass() {
        return switch (alert) {
            case EXPIRED -> "bg-red-100 text-red-700 dark:bg-red-900/40 dark:text-red-300";
            case DUE_WITHIN_10_DAYS -> "bg-orange-100 text-orange-700 dark:bg-orange-900/40 dark:text-orange-300";
            case DUE_WITHIN_ONE_MONTH -> "bg-yellow-100 text-yellow-800 dark:bg-yellow-900/40 dark:text-yellow-300";
            case NORMAL -> "bg-emerald-100 text-emerald-700 dark:bg-emerald-900/40 dark:text-emerald-300";
            case NO_EXPIRY_DATE -> "bg-gray-100 text-gray-700 dark:bg-gray-700 dark:text-gray-300";
        };
    }
}
