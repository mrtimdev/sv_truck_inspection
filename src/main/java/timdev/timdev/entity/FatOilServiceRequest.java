package timdev.timdev.entity;

import java.time.LocalDateTime;

import org.hibernate.envers.Audited;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import timdev.timdev.enums.DeductionStatus;
import timdev.timdev.listener.AuditListener;

@Entity
@Table(name = "fat_oil_service_requests", uniqueConstraints = @UniqueConstraint(name = "uk_fat_oil_request_cycle", columnNames = {
        "truck_id", "request_type", "latest_report_id" }))

@Audited
@EntityListeners(AuditListener.class)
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

    @Column(name = "km_for_next_destination")
    private Double kmForNextDestination;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_id")
    private User approvedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rejected_by_id")
    private User rejectedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "approval_comment", length = 1000)
    private String approvalComment;

    @Column(name = "rejected_at")
    private LocalDateTime rejectedAt;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @Column(name = "telegram_message_id")
    private Long telegramMessageId;

    @Enumerated(EnumType.STRING)
    @Column(name = "deduction_status", nullable = false, length = 20)
    private DeductionStatus deductionStatus = DeductionStatus.PENDING;

    @Column(name = "deduction_date")
    private LocalDateTime deductionDate;

    @Column(name = "deduction_id")
    private Long deductionId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_id")
    private User updatedBy;

    // Helper methods
    public void approve(User approver, String comment) {
        this.status = FatOilRequestStatus.APPROVED;
        this.approvedBy = approver;
        this.approvedAt = LocalDateTime.now();
        this.approvalComment = comment;
        this.deductionStatus = DeductionStatus.PENDING;
        this.deductionDate = null;
        this.deductionId = null;
        this.rejectedBy = null;
        this.rejectedAt = null;
        this.rejectionReason = null;
    }

    public void reject(User rejector, String comment) {
        this.status = FatOilRequestStatus.REJECTED;
        this.rejectedBy = rejector;
        this.rejectedAt = LocalDateTime.now();
        this.approvalComment = null;
        this.deductionStatus = DeductionStatus.PENDING;
        this.deductionDate = null;
        this.deductionId = null;
        this.approvedBy = null;
        this.approvedAt = null;
        this.rejectionReason = comment;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (status == null) {
            status = FatOilRequestStatus.PENDING;
        }
        if (deductionStatus == null) {
            deductionStatus = DeductionStatus.PENDING;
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

    public User getApprovedBy() {
        return approvedBy;
    }

    public User getRejectedBy() {
        return rejectedBy;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }

    public String getApprovalComment() {
        return approvalComment;
    }

    public void setApprovalComment(String approvalComment) {
        this.approvalComment = approvalComment;
    }

    public LocalDateTime getRejectedAt() {
        return rejectedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getReason() {
        return reason;
    }

    public Double getKmForNextDestination() { return kmForNextDestination; }
    public void setKmForNextDestination(Double kmForNextDestination) { this.kmForNextDestination = kmForNextDestination; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public User getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(User updatedBy) {
        this.updatedBy = updatedBy;
        this.updatedAt = updatedBy == null ? null : LocalDateTime.now();
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Long getTelegramMessageId() {
        return telegramMessageId;
    }

    public void setTelegramMessageId(Long telegramMessageId) {
        this.telegramMessageId = telegramMessageId;
    }

    public DeductionStatus getDeductionStatus() { return deductionStatus; }
    public void setDeductionStatus(DeductionStatus deductionStatus) {
        this.deductionStatus = deductionStatus == null ? DeductionStatus.PENDING : deductionStatus;
    }
    public LocalDateTime getDeductionDate() { return deductionDate; }
    public void setDeductionDate(LocalDateTime deductionDate) { this.deductionDate = deductionDate; }
    public Long getDeductionId() { return deductionId; }
    public void setDeductionId(Long deductionId) { this.deductionId = deductionId; }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
