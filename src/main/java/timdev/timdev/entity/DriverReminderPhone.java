package timdev.timdev.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class DriverReminderPhone {
    @Id
    private Long driverId;

    @Column(nullable = false, length = 16)
    private String phone;
}
