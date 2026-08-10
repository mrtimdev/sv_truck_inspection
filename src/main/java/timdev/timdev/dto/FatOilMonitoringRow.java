package timdev.timdev.dto;

import java.time.LocalDate;

import timdev.timdev.entity.Truck;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.enums.FatOilRequestStatus;

public record FatOilMonitoringRow(
        Truck truck,
        FatOilRequestType type,
        String statusColor,
        Double remainingKm,
        Double serviceIntervalKm,
        Long latestReportId,
        LocalDate latestServiceDate,
        FatOilRequestStatus requestStatus) {

    public String selectionValue() {
        return type.name() + ":" + truck.getId();
    }

    public boolean isRed() {
        return "red".equals(statusColor);
    }

    public boolean requested() {
        return requestStatus != null;
    }
}
