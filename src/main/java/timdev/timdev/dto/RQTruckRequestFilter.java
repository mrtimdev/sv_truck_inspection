package timdev.timdev.dto;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import timdev.timdev.enums.RQRequestStatus;
import timdev.timdev.enums.RQRequestType;

public class RQTruckRequestFilter {

    private Long rqTruckId;
    private RQRequestType requestType;
    private RQRequestStatus status;
    private String priority;
    private String keyword;
    private String requestDateSort = "ASC";

    @DateTimeFormat(pattern = "dd-MM-yyyy")
    private LocalDate requestDateFrom;

    @DateTimeFormat(pattern = "dd-MM-yyyy")
    private LocalDate requestDateTo;

    @DateTimeFormat(pattern = "dd-MM-yyyy")
    private LocalDate expectedDateFrom;

    @DateTimeFormat(pattern = "dd-MM-yyyy")
    private LocalDate expectedDateTo;

    public boolean hasFilters() {
        return rqTruckId != null
                || requestType != null
                || status != null
                || hasText(priority)
                || hasText(keyword)
                || "DESC".equals(requestDateSort)
                || requestDateFrom != null
                || requestDateTo != null
                || expectedDateFrom != null
                || expectedDateTo != null;
    }

    public boolean hasFiltersWithoutRequestType() {
        return rqTruckId != null
                || status != null
                || hasText(priority)
                || hasText(keyword)
                || "DESC".equals(requestDateSort)
                || requestDateFrom != null
                || requestDateTo != null
                || expectedDateFrom != null
                || expectedDateTo != null;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public Long getRqTruckId() {
        return rqTruckId;
    }

    public void setRqTruckId(Long rqTruckId) {
        this.rqTruckId = rqTruckId;
    }

    public RQRequestType getRequestType() {
        return requestType;
    }

    public void setRequestType(RQRequestType requestType) {
        this.requestType = requestType;
    }

    public RQRequestStatus getStatus() {
        return status;
    }

    public void setStatus(RQRequestStatus status) {
        this.status = status;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public String getRequestDateSort() {
        return requestDateSort;
    }

    public void setRequestDateSort(String requestDateSort) {
        this.requestDateSort = "DESC".equalsIgnoreCase(requestDateSort) ? "DESC" : "ASC";
    }

    public LocalDate getRequestDateFrom() {
        return requestDateFrom;
    }

    public void setRequestDateFrom(LocalDate requestDateFrom) {
        this.requestDateFrom = requestDateFrom;
    }

    public LocalDate getRequestDateTo() {
        return requestDateTo;
    }

    public void setRequestDateTo(LocalDate requestDateTo) {
        this.requestDateTo = requestDateTo;
    }

    public LocalDate getExpectedDateFrom() {
        return expectedDateFrom;
    }

    public void setExpectedDateFrom(LocalDate expectedDateFrom) {
        this.expectedDateFrom = expectedDateFrom;
    }

    public LocalDate getExpectedDateTo() {
        return expectedDateTo;
    }

    public void setExpectedDateTo(LocalDate expectedDateTo) {
        this.expectedDateTo = expectedDateTo;
    }
}
