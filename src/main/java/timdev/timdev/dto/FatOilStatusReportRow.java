package timdev.timdev.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.OilStatus;

public class FatOilStatusReportRow {

    private final String reportType;
    private final Long reportId;
    private final Long truckId;
    private final String licensePlate;
    private final LocalDate reportDate;
    private final Double currentKmForNextChange;
    private final Double entryKmBalance;
    private final OilStatus entryStatus;
    private final String locationChanged;
    private final String createdBy;
    private final LocalDateTime createdAt;

    private FatOilStatusReportRow(String reportType, Long reportId, Long truckId, String licensePlate,
            LocalDate reportDate, Double currentKmForNextChange, Double entryKmBalance, OilStatus entryStatus,
            String locationChanged, String createdBy, LocalDateTime createdAt) {
        this.reportType = reportType;
        this.reportId = reportId;
        this.truckId = truckId;
        this.licensePlate = licensePlate;
        this.reportDate = reportDate;
        this.currentKmForNextChange = currentKmForNextChange;
        this.entryKmBalance = entryKmBalance;
        this.entryStatus = entryStatus;
        this.locationChanged = locationChanged;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public static FatOilStatusReportRow from(TruckOilsReport report) {
        return new FatOilStatusReportRow(
                "OILS",
                report.getId(),
                report.getTruck().getId(),
                report.getTruck().getLicensePlate(),
                report.getDate(),
                report.getCurrentKmForNextChange(),
                report.getEntryKmBalance(),
                report.getEntryStatus(),
                report.getLocationChanged(),
                report.getCreatedBy() == null ? null : report.getCreatedBy().fullName(),
                report.getCreatedAt());
    }

    public static FatOilStatusReportRow from(TruckFatsReport report) {
        return new FatOilStatusReportRow(
                "FATS",
                report.getId(),
                report.getTruck().getId(),
                report.getTruck().getLicensePlate(),
                report.getDate(),
                report.getCurrentKmForNextChange(),
                report.getEntryKmBalance(),
                report.getEntryStatus(),
                report.getLocationChanged(),
                report.getCreatedBy() == null ? null : report.getCreatedBy().fullName(),
                report.getCreatedAt());
    }

    public String getStatusKey() {
        return entryStatus == null || entryStatus == OilStatus.COMPLETED ? "UNKNOWN" : entryStatus.name();
    }

    public String getReportType() {
        return reportType;
    }

    public Long getReportId() {
        return reportId;
    }

    public Long getTruckId() {
        return truckId;
    }

    public String getLicensePlate() {
        return licensePlate;
    }

    public LocalDate getReportDate() {
        return reportDate;
    }

    public Double getCurrentKmForNextChange() {
        return currentKmForNextChange;
    }

    public Double getEntryKmBalance() {
        return entryKmBalance;
    }

    public OilStatus getEntryStatus() {
        return entryStatus;
    }

    public String getLocationChanged() {
        return locationChanged;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
