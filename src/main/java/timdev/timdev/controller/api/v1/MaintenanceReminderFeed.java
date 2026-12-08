package timdev.timdev.controller.api.v1;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import timdev.timdev.service.ReminderToken;
import java.security.MessageDigest;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import timdev.timdev.service.HrDriverDirectory;
import timdev.timdev.service.HrDriverDirectory.Assignment;
import java.util.function.Function;
import java.util.stream.Collectors;
import timdev.timdev.repository.DriverReminderPhoneRepository;
import timdev.timdev.repository.ManualReminderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import timdev.timdev.entity.*;
import timdev.timdev.enums.MaintenanceColor;
import timdev.timdev.repository.MaintenanceReminderRepository;
import timdev.timdev.repository.DriverReminderScheduleRepository;
import timdev.timdev.repository.TruckRepository;

@RestController
public class MaintenanceReminderFeed {
    private final MaintenanceReminderRepository reminders;
    private final DriverReminderScheduleRepository schedules;
    private final TruckRepository trucks;
    private final ManualReminderRepository manual;
    private final timdev.timdev.repository.ReminderAttemptRepository attempts;
    private final HrDriverDirectory directory;
    private final DriverReminderPhoneRepository phones;
    private final String token;

    public MaintenanceReminderFeed(MaintenanceReminderRepository reminders,
                                   DriverReminderScheduleRepository schedules, TruckRepository trucks, ManualReminderRepository manual,
                                   timdev.timdev.repository.ReminderAttemptRepository attempts,
                                   HrDriverDirectory directory, DriverReminderPhoneRepository phones,
                                   @Value("${maintenance.reminder.token:}") String token) throws IOException {
        this.reminders = reminders;
        this.schedules = schedules;
        this.trucks = trucks;
        this.manual = manual;
        this.directory = directory;
        this.phones = phones;
        this.attempts = attempts;
        this.token = ReminderToken.load(token);
    }

    public record Due(String key, String plate, String maintenance, MaintenanceColor status, double balance,
                      String phone, List<String> phoneNumbers, boolean allRegistered, String username, String driverName, String driverNativeName,
                      Double currentKm, Double dueKm) {}

    private enum Work {
        GREASING("Shoot fats", Truck::fatsMaintenanceColor, Truck::getKmFatsBalance, Truck::fatsDueKm),
        ENGINE_OIL("Change oils", Truck::oilsMaintenanceColor, Truck::getKmOilsBalance, Truck::oilsDueKm);

        final String label;
        final Function<Truck, MaintenanceColor> color;
        final Function<Truck, Double> balance, target;

        Work(String label, Function<Truck, MaintenanceColor> color,
             Function<Truck, Double> balance, Function<Truck, Double> target) {
            this.label = label;
            this.color = color;
            this.balance = balance;
            this.target = target;
        }
    }

    public record Upcoming(String plate, String maintenance, MaintenanceColor status, String driver,
                           Double currentKm, Double dueKm, LocalDateTime nextTime, String warning) {}

    @Transactional(readOnly = true)
    public List<Upcoming> upcoming(LocalDateTime now) {
        var shared = schedules.findById(DriverReminderSchedule.SHARED_ID);
        List<Upcoming> rows = new ArrayList<>();
        if (shared.isPresent()) {
            var slots = shared.get().slots();
            if (slots.isEmpty()) return rows;
            var drivers = directory.all();
            LocalDateTime next = slots.keySet().stream().map(t -> nextOccurrence(now, t))
                    .min(LocalDateTime::compareTo).orElseThrow();
            for (Truck truck : trucks.findAll()) {
                var assignment = HrDriverDirectory.match(drivers, truck.getLicensePlate());
                for (Work work : Work.values()) {
                    var status = work.color.apply(truck);
                    if (status == MaintenanceColor.RED || status == MaintenanceColor.YELLOW)
                        rows.add(upcomingRow(truck, work, status, next, assignment));
                }
            }
        } else {
            var legacy = reminders.findAll();
            if (legacy.isEmpty()) return rows;
            var drivers = directory.all();
            for (var schedule : legacy) {
                Truck truck = schedule.getTruck();
                var assignment = HrDriverDirectory.match(drivers, truck.getLicensePlate());
                for (Work work : Work.values()) {
                    var status = work.color.apply(truck);
                    var time = work == Work.GREASING
                            ? slotFor(status, schedule.getFatsRed(), schedule.getFatsYellow())
                            : slotFor(status, schedule.getOilsRed(), schedule.getOilsYellow());
                    if (time != null) rows.add(upcomingRow(truck, work, status, nextOccurrence(now, time), assignment));
                }
            }
        }
        rows.sort(java.util.Comparator.comparing(Upcoming::nextTime).thenComparing(Upcoming::plate)
                .thenComparing(Upcoming::maintenance));
        return rows;
    }

    private static LocalDateTime nextOccurrence(LocalDateTime now, LocalTime time) {
        var today = now.toLocalDate().atTime(time);
        return today.isBefore(now.truncatedTo(java.time.temporal.ChronoUnit.MINUTES)) ? today.plusDays(1) : today;
    }

    private static Upcoming upcomingRow(Truck truck, Work work, MaintenanceColor status, LocalDateTime next,
                                        Assignment assignment) {
        var driver = assignment.driver();
        String name = driver == null ? null : (driver.latinName() == null ? driver.name() : driver.latinName());
        return new Upcoming(truck.getLicensePlate(), work == Work.GREASING ? "Greasing" : "Engine Oil", status,
                name, truck.getCurrentKm(), work.target.apply(truck), next, assignment.warning());
    }

    private static LocalTime slotFor(MaintenanceColor status, LocalTime red, LocalTime yellow) {
        return switch (status) {
            case RED -> red;
            case YELLOW -> yellow;
            default -> null;
        };
    }

    @Transactional
    public int queueManualRun() {
        Instant now = Instant.now();
        manual.deleteByRequestedAtLessThanEqual(now.minus(Duration.ofDays(1)));
        List<ManualReminder> requests = new ArrayList<>();
        var drivers = directory.all();
        for (Truck truck : trucks.findAll()) {
            var assignment = HrDriverDirectory.match(drivers, truck.getLicensePlate());
            for (Work work : Work.values()) queueIfDue(requests, now, truck, work, assignment);
        }
        manual.saveAll(requests);
        return requests.size();
    }

    private void queueIfDue(List<ManualReminder> requests, Instant now, Truck truck, Work work, Assignment assignment) {
        MaintenanceColor status = work.color.apply(truck);
        if (status == MaintenanceColor.RED || status == MaintenanceColor.YELLOW) {
            if (blocked(truck, work, status, assignment.warning())) return;
            requests.add(new ManualReminder(now, truck, assignment.driver().id(), work.label, status.name()));
        }
    }

    private boolean blocked(Truck truck, Work work, MaintenanceColor status, String warning) {
        if (warning.isEmpty()) return false;
        String key = "hr-warning/" + LocalDate.now(ZoneId.of("Asia/Phnom_Penh")) + "/" + truck.getId() + "/" + work.label + "/" + status;
        var id = java.util.UUID.nameUUIDFromBytes((key + "/" + warning).getBytes(StandardCharsets.UTF_8));
        if (!attempts.existsById(id)) {
            var attempt = new ReminderAttempt();
            attempt.setId(id);
            attempt.setPlate(truck.getLicensePlate());
            attempt.setReminderKey(key);
            attempt.setOccurredAt(Instant.now());
            attempt.setMaintenance(work.label);
            attempt.setStatus(status.name());
            attempt.setOutcome("Warning");
            attempt.setDetail(warning);
            attempts.save(attempt);
        }
        return true;
    }

    private boolean authorized(String supplied) {
        return !token.isBlank() && MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping("/api/v1/maintenance-reminders/attempt")
    public ResponseEntity<Void> attempt(@RequestHeader(value="X-Reminder-Token", defaultValue="") String supplied,
                                         @jakarta.validation.Valid @RequestBody ReminderAttempt attempt) {
        if (!authorized(supplied)) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        attempts.save(attempt);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/maintenance-reminders/due")
    @Transactional
    public ResponseEntity<List<Due>> due(@RequestHeader(value = "X-Reminder-Token", defaultValue = "") String supplied) {
        if (!authorized(supplied)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Phnom_Penh"));
        List<Due> result = new ArrayList<>();
        var requests = manual.findByRequestedAtAfterOrderById(Instant.now().minus(Duration.ofDays(1)));
        var shared = schedules.findById(DriverReminderSchedule.SHARED_ID);
        if (requests.isEmpty() && shared.isPresent()
                && shared.get().slots().keySet().stream().noneMatch(t -> !t.isAfter(now.toLocalTime()))) return ResponseEntity.ok(result);
        var preferences = phones.preferredNumbers();
        var drivers = directory.all();
        var fleet = trucks.findAll();
        if (!requests.isEmpty()) {
            Map<Long, Truck> assigned = fleet.stream()
                    .collect(Collectors.toMap(Truck::getId, truck -> truck));
            for (ManualReminder request : requests) {
                Truck truck = assigned.get(request.getTruckId());
                if (truck == null) continue;
                var assignment = HrDriverDirectory.match(drivers, truck.getLicensePlate());
                for (Work work : Work.values()) {
                    if (!work.label.equals(request.getMaintenance())) continue;
                    MaintenanceColor status = work.color.apply(truck);
                    if ((status == MaintenanceColor.RED || status == MaintenanceColor.YELLOW)
                            && status.name().equals(request.getMaintenanceStatus())) {
                        if (blocked(truck, work, status, assignment.warning())) continue;
                        if (!assignment.driver().id().equals(request.getHrDriverId())) {
                            blocked(truck, work, status, "Queued driver assignment changed. Request a new reminder.");
                            continue;
                        }
                        result.add(message("manual/" + request.getId(), truck, work, status, assignment.driver(), preferences));
                    }
                }
            }
        }
        if (shared.isPresent()) {
            var elapsed = shared.get().slots().entrySet().stream()
                    .filter(slot -> !slot.getKey().isAfter(now.toLocalTime())).toList();
            if (elapsed.isEmpty()) return ResponseEntity.ok(result);
            for (Truck truck : fleet) {
                var assignment = HrDriverDirectory.match(drivers, truck.getLicensePlate());
                for (var slot : elapsed) {
                    LocalTime time = slot.getKey();
                    addDue(result, now, truck, Work.GREASING, time, time, slot.getValue(), assignment, preferences);
                    addDue(result, now, truck, Work.ENGINE_OIL, time, time, slot.getValue(), assignment, preferences);
                }
            }
            return ResponseEntity.ok(result);
        }
        // Existing per-truck times apply until the first shared schedule is saved.
        for (MaintenanceReminder schedule : reminders.findAll()) {
            Truck truck = schedule.getTruck();
            var assignment = HrDriverDirectory.match(drivers, truck.getLicensePlate());
            addDue(result, now, truck, Work.GREASING, schedule.getFatsRed(), schedule.getFatsYellow(), null, assignment, preferences);
            addDue(result, now, truck, Work.ENGINE_OIL, schedule.getOilsRed(), schedule.getOilsYellow(), null, assignment, preferences);
        }
        return ResponseEntity.ok(result);
    }

    private void addDue(List<Due> result, LocalDateTime now, Truck truck, Work work,
                       LocalTime red, LocalTime yellow, String deliveryRevision, Assignment assignment, Map<Long, String> preferences) {
        MaintenanceColor status = work.color.apply(truck);
        LocalTime time = slotFor(status, red, yellow);
        if (time == null || now.toLocalTime().isBefore(time)) return;
        if (blocked(truck, work, status, assignment.warning())) return;
        String key = String.join("/", now.toLocalDate().toString(), truck.getId().toString(),
                "hr-" + assignment.driver().id(), work.label, status.name());
        if (deliveryRevision != null && !deliveryRevision.isEmpty()) key += "/" + deliveryRevision;
        result.add(message(key, truck, work, status, assignment.driver(), preferences));
    }

    private static Due message(String key, Truck truck, Work work, MaintenanceColor status, HrDriverDirectory.Entry driver, Map<Long, String> preferences) {
        String preferred = preferences.get(driver.id());
        boolean allRegistered = preferred == null || !driver.phones().contains(preferred);
        driver = driver.withPreferredPhone(preferred);
        return new Due(key, truck.getLicensePlate(), work.label, status, work.balance.apply(truck), driver.phone(), driver.phones(), allRegistered, null,
                driver.latinName(), driver.name(), truck.getCurrentKm(),
                work.target.apply(truck));
    }
}
