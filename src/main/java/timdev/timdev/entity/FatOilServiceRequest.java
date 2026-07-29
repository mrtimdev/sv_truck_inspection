package timdev.timdev.entity;

import java.time.LocalDateTime;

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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import timdev.timdev.enums.FatOilRequestStatus;
import timdev.timdev.enums.FatOilRequestType;

@Entity
@Table(
        name = "fat_oil_service_requests",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_fat_oil_request_cycle",
                columnNames = {"truck_id", "request_type", "latest_report_id"}))
public class FatOilServiceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "truck_id", nullable = false)
    private Truck truck;

    @Column(name = "latest_report_id", nullable = false)
    private Long latestReportId;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false, length = 12)
    private FatOilRequestType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private FatOilRequestStatus status = FatOilRequestStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    private User requester;

    @Column(length = 1000)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (status == null) {
            status = FatOilRequestStatus.PENDING;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Truck getTruck() {
        return truck;
    }

    public void setTruck(Truck truck) {
        this.truck = truck;
    }

    public Long getLatestReportId() {
        return latestReportId;
    }

    public void setLatestReportId(Long latestReportId) {
        this.latestReportId = latestReportId;
    }

    public FatOilRequestType getType() {
        return type;
    }

    public void setType(FatOilRequestType type) {
        this.type = type;
    }

    public FatOilRequestStatus getStatus() {
        return status;
    }

    public void setStatus(FatOilRequestStatus status) {
        this.status = status;
    }

    public User getRequester() {
        return requester;
    }

    public void setRequester(User requester) {
        this.requester = requester;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
