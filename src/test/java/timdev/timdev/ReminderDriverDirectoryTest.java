package timdev.timdev;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.time.LocalTime;
import timdev.timdev.entity.DriverReminderSchedule;
import timdev.timdev.entity.Truck;
import timdev.timdev.enums.MaintenanceColor;
import timdev.timdev.repository.DriverReminderScheduleRepository;
import timdev.timdev.repository.ManualReminderRepository;
import timdev.timdev.repository.TruckRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import timdev.timdev.controller.api.v1.MaintenanceReminderFeed;
import timdev.timdev.repository.DriverReminderPhoneRepository;
import timdev.timdev.service.HrDriverDirectory;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ReminderDriverDirectoryTest {
    @Test
    void directoryUsesWorkerTokenStableIdsAndPreferredNumbers() throws Exception {
        var hr = mock(HrDriverDirectory.class);
        var phones = mock(DriverReminderPhoneRepository.class);
        var feed = new MaintenanceReminderFeed(null, null, null, null, null, hr, phones, "test-credential");
        assertThat(feed.drivers("").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verifyNoInteractions(hr);
        when(hr.all()).thenReturn(List.of(
                new HrDriverDirectory.Entry(7L, "A", "Driver", "Driver", "ACTIVE",
                        List.of("012345678", "+85598765432"), null, null),
                new HrDriverDirectory.Entry(8L, "B", "Former", null, "INACTIVE", List.of(), null, null)));
        when(phones.preferredNumbers()).thenReturn(Map.of(7L, "+85598765432"));
        assertThat(feed.drivers("test-credential").getBody()).containsExactly(
                new MaintenanceReminderFeed.Recipient(7L, "Driver", List.of("+85598765432", "+85512345678")));
    }

    @Test
    void assignedDriverWithNoPhoneCanReceiveBotRemindersWithStableSlotIdentity() throws Exception {
        var hr = mock(HrDriverDirectory.class);
        var phones = mock(DriverReminderPhoneRepository.class);
        var schedules = mock(DriverReminderScheduleRepository.class);
        var fleet = mock(TruckRepository.class);
        var manual = mock(ManualReminderRepository.class);
        var truck = mock(Truck.class);
        when(truck.getId()).thenReturn(8L);
        when(truck.getLicensePlate()).thenReturn("A1");
        when(truck.fatsMaintenanceColor()).thenReturn(MaintenanceColor.YELLOW, MaintenanceColor.RED);
        when(truck.oilsMaintenanceColor()).thenReturn(MaintenanceColor.NORMAL);
        when(fleet.findAll()).thenReturn(List.of(truck));
        when(hr.all()).thenReturn(List.of(new HrDriverDirectory.Entry(7L, "A", "Driver", null, "ACTIVE",
                List.of(), "A1", new HrDriverDirectory.CurrentTruck(8L, "A1"))));
        var schedule = new DriverReminderSchedule();
        schedule.replaceTimes(List.of(LocalTime.MIDNIGHT));
        when(schedules.findById(DriverReminderSchedule.SHARED_ID)).thenReturn(Optional.of(schedule));
        var feed = new MaintenanceReminderFeed(null, schedules, fleet, manual, null, hr, phones, "test-credential");
        var first = feed.due("test-credential").getBody().get(0);
        var second = feed.due("test-credential").getBody().get(0);
        assertThat(first.driverId()).isEqualTo(7L);
        assertThat(first.phoneNumbers()).isEmpty();
        assertThat(second.status()).isEqualTo(MaintenanceColor.RED);
        assertThat(second.slotKey()).isEqualTo(first.slotKey());
    }
}
