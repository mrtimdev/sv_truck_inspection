package timdev.timdev.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import timdev.timdev.enums.RQRequestStatus;
import timdev.timdev.enums.RQRequestType;

@Entity
@Table(name = "rq_truck", uniqueConstraints = {
        @UniqueConstraint(columnNames = "truck_number")
})
public class RQTruck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Truck number is required")
    @Column(name = "truck_number", nullable = false, length = 100)
    private String truckNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type")
    private RQRequestType legacyRequestType = RQRequestType.REPAIR;

    @Column(name = "request_title", length = 180)
    private String legacyRequestTitle = "Truck master data";

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private RQRequestStatus legacyStatus = RQRequestStatus.PENDING;

    private boolean active = true;

    @Column(name = "has_driver", nullable = false)
    private boolean hasDriver = true;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public RQTruck() {
    }

    public RQTruck(String truckNumber) {
        this.truckNumber = truckNumber;
    }

    @PrePersist
    public void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    public void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTruckNumber() {
        return truckNumber;
    }

    public void setTruckNumber(String truckNumber) {
        this.truckNumber = truckNumber;
    }

    public RQRequestType getLegacyRequestType() {
        return legacyRequestType;
    }

    public void setLegacyRequestType(RQRequestType legacyRequestType) {
        this.legacyRequestType = legacyRequestType;
    }

    public String getLegacyRequestTitle() {
        return legacyRequestTitle;
    }

    public void setLegacyRequestTitle(String legacyRequestTitle) {
        this.legacyRequestTitle = legacyRequestTitle;
    }

    public RQRequestStatus getLegacyStatus() {
        return legacyStatus;
    }

    public void setLegacyStatus(RQRequestStatus legacyStatus) {
        this.legacyStatus = legacyStatus;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isHasDriver() {
        return hasDriver;
    }

    public void setHasDriver(boolean hasDriver) {
        this.hasDriver = hasDriver;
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
}
