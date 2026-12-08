package timdev.timdev.repository;

import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;
import timdev.timdev.entity.DriverReminderPhone;

public interface DriverReminderPhoneRepository extends JpaRepository<DriverReminderPhone, Long> {
    default Map<Long, String> preferredNumbers() {
        return findAll().stream().collect(Collectors.toMap(DriverReminderPhone::getDriverId, DriverReminderPhone::getPhone));
    }
}
