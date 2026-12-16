package timdev.timdev.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
public class ManualReminder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(length = 36)
    private String requestId;
    private Instant requestedAt;
    private Long truckId;
    private Long driverId; // Previous local assignment, retained for existing rows.
    private Long hrDriverId;
    private String maintenance;
    private String maintenanceStatus;
    private Double dueKm;

    public ManualReminder(Instant requestedAt, Truck truck, Long hrDriverId, String maintenance, String status, Double dueKm, String requestId) {
        this.dueKm = dueKm;
        this.requestId = requestId;
        this.requestedAt = requestedAt;
        this.truckId = truck.getId();
        this.hrDriverId = hrDriverId;
        this.maintenance = maintenance;
        this.maintenanceStatus = status;
    }
}
