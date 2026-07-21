package timdev.timdev.dto;

import java.util.List;

public class FatOilStatusDetailsResponse {

    private final String licensePlate;
    private final String reportType;
    private final String entryStatus;
    private final int page;
    private final int size;
    private final long totalElements;
    private final int totalPages;
    private final List<FatOilStatusReportRow> reports;

    public FatOilStatusDetailsResponse(String licensePlate, String reportType, String entryStatus,
            int page, int size, long totalElements, int totalPages, List<FatOilStatusReportRow> reports) {
        this.licensePlate = licensePlate;
        this.reportType = reportType;
        this.entryStatus = entryStatus;
        this.page = page;
        this.size = size;
        this.totalElements = totalElements;
        this.totalPages = totalPages;
        this.reports = reports;
    }

    public String getLicensePlate() { return licensePlate; }
    public String getReportType() { return reportType; }
    public String getEntryStatus() { return entryStatus; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public long getTotalElements() { return totalElements; }
    public int getTotalPages() { return totalPages; }
    public List<FatOilStatusReportRow> getReports() { return reports; }
}
