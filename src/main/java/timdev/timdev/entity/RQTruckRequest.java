package timdev.timdev.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import timdev.timdev.enums.RQRequestStatus;
import timdev.timdev.enums.RQRequestType;

@Entity
@Table(name = "rq_truck_requests")
public class RQTruckRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RQRequestType requestType;

    @NotNull(message = "Truck number is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "rq_truck_id", nullable = false)
    private RQTruck rqTruck;

    @NotBlank(message = "Request title is required")
    @Column(nullable = false, length = 180)
    private String requestTitle;

    @NotBlank(message = "Request number is required")
    @Pattern(regexp = "\\d{5}", message = "Request number must contain exactly 5 digits")
    @Column(length = 5)
    private String requestNumber;

    @Column(length = 40)
    private String priority = "NORMAL";

    @Column(columnDefinition = "TEXT")
    private String description;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate requestDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate expectedDate;

    @Column(name = "has_driver", nullable = false)
    private boolean hasDriver = true;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @Column(name = "obviously_received_date")
    private LocalDate obviouslyReceivedDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RQRequestStatus status = RQRequestStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "expected_date_updated_by")
    private User expectedDateUpdatedBy;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime completedAt;

    @PrePersist
    public void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (requestDate == null) {
            requestDate = now.toLocalDate();
        }
        if (status == null) {
            status = RQRequestStatus.PENDING;
        }
    }

    @PreUpdate
    public void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public boolean canUpdateExpectedDate() {
        return expectedDate == null && RQRequestStatus.PENDING.equals(status);
    }

    public String getTruckNumber() {
        return rqTruck == null ? "" : rqTruck.getTruckNumber();
    }

    public Integer getTotalDays() {
        LocalDate startDate = requestDate != null ? requestDate : (createdAt == null ? null : createdAt.toLocalDate());
        if (startDate == null || obviouslyReceivedDate == null) {
            return null;
        }
        return Math.toIntExact(ChronoUnit.DAYS.between(startDate, obviouslyReceivedDate) + 1);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public RQRequestType getRequestType() {
        return requestType;
    }

    public void setRequestType(RQRequestType requestType) {
        this.requestType = requestType;
    }

    public RQTruck getRqTruck() {
        return rqTruck;
    }

    public void setRqTruck(RQTruck rqTruck) {
        this.rqTruck = rqTruck;
    }

    public String getRequestTitle() {
        return requestTitle;
    }

    public void setRequestTitle(String requestTitle) {
        this.requestTitle = requestTitle;
    }

    public String getRequestNumber() {
        return requestNumber;
    }

    public void setRequestNumber(String requestNumber) {
        this.requestNumber = requestNumber;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDate getRequestDate() {
        return requestDate;
    }

    public void setRequestDate(LocalDate requestDate) {
        this.requestDate = requestDate;
    }

    public LocalDate getExpectedDate() {
        return expectedDate;
    }

    public void setExpectedDate(LocalDate expectedDate) {
        this.expectedDate = expectedDate;
    }

    public boolean isHasDriver() {
        return hasDriver;
    }

    public void setHasDriver(boolean hasDriver) {
        this.hasDriver = hasDriver;
    }

    public LocalDate getObviouslyReceivedDate() {
        return obviouslyReceivedDate;
    }

    public void setObviouslyReceivedDate(LocalDate obviouslyReceivedDate) {
        this.obviouslyReceivedDate = obviouslyReceivedDate;
    }

    public RQRequestStatus getStatus() {
        return status;
    }

    public void setStatus(RQRequestStatus status) {
        this.status = status;
    }

    public User getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(User createdBy) {
        this.createdBy = createdBy;
    }

    public User getExpectedDateUpdatedBy() {
        return expectedDateUpdatedBy;
    }

    public void setExpectedDateUpdatedBy(User expectedDateUpdatedBy) {
        this.expectedDateUpdatedBy = expectedDateUpdatedBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }
}
