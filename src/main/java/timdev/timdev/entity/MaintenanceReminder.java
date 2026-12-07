package timdev.timdev.entity;

import java.time.LocalTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class MaintenanceReminder {
    @Id
    private Long truckId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "truck_id")
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private Truck truck;

    private LocalTime fatsRed;
    private LocalTime fatsYellow;
    private LocalTime oilsRed;
    private LocalTime oilsYellow;
}
