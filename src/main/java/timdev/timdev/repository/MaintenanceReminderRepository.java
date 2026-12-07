package timdev.timdev.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import timdev.timdev.entity.MaintenanceReminder;

public interface MaintenanceReminderRepository extends JpaRepository<MaintenanceReminder, Long> {
    @Query("select r from MaintenanceReminder r join fetch r.truck t join fetch t.driver")
    List<MaintenanceReminder> findWithDriver();
}
