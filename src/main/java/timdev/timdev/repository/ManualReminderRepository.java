package timdev.timdev.repository;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import timdev.timdev.entity.ManualReminder;

public interface ManualReminderRepository extends JpaRepository<ManualReminder, Long> {
    List<ManualReminder> findByRequestedAtAfterOrderById(Instant cutoff);
    List<ManualReminder> findByDueKmIsNotNullOrRequestedAtAfterOrderById(Instant cutoff);
    boolean existsByRequestId(String requestId);
    boolean existsByTruckIdAndHrDriverIdAndMaintenanceAndMaintenanceStatusAndDueKm(
            Long truckId, Long driverId, String maintenance, String status, Double dueKm);
}
