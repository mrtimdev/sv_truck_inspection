package timdev.timdev.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import timdev.timdev.entity.DriverReminderSchedule;

public interface DriverReminderScheduleRepository extends JpaRepository<DriverReminderSchedule, Long> {}
