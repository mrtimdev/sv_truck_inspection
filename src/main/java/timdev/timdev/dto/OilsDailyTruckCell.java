package timdev.timdev.dto;

import java.time.LocalDate;

import timdev.timdev.enums.OilStatus;

/** Historical oil status of one truck at the end of one calendar day. */
public record OilsDailyTruckCell(
        LocalDate date,
        double currentKm,
        double targetKm,
        double balanceKm,
        OilStatus status,
        boolean changed,
        Long oilReportId) {

    public String rowColorClass() {
        return switch (status) {
            case SCHEDULED -> "bg-[#E87A7AFF] need-to-update text-white";
            case OVERDUE -> "bg-[#ff0000] need-to-update text-white";
            case PENDING -> "bg-yellow-500 need-to-update text-white";
            default -> "insufficient final-condition";
        };
    }
}
