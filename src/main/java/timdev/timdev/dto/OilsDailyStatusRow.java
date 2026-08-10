package timdev.timdev.dto;

import java.time.LocalDate;

/** Daily oil-change totals for one calendar day in the selected range. */
public record OilsDailyStatusRow(
        LocalDate date,
        long dueTruckCount,
        long changedTruckCount) {
}
