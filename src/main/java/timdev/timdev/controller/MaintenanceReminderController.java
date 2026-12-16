package timdev.timdev.controller;

import java.time.LocalTime;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import timdev.timdev.entity.DriverReminderPhone;
import timdev.timdev.repository.DriverReminderPhoneRepository;
import timdev.timdev.entity.DriverReminderSchedule;
import timdev.timdev.repository.DriverReminderScheduleRepository;
import timdev.timdev.service.HrDriverDirectory;
import timdev.timdev.repository.MaintenanceReminderRepository;

@Controller
@RequiredArgsConstructor
@RequestMapping("/settings/maintenance-reminders")
public class MaintenanceReminderController {
    private final DriverReminderScheduleRepository schedules;
    private final HrDriverDirectory drivers;
    private final timdev.timdev.service.ReminderPipeline pipeline;
    private final DriverReminderPhoneRepository phones;
    private final org.springframework.web.client.RestClient reminderWorkerClient;
    private final MaintenanceReminderRepository previousSchedules;

    private final timdev.timdev.controller.api.v1.MaintenanceReminderFeed feed;

    @PostMapping(params = "sendNow", headers = "X-Requested-With!=XMLHttpRequest")
    public String sendNow(@RequestParam(required = false) UUID requestId, RedirectAttributes flash) {
        int count = feed.queueManualRun(requestId);
        flash.addFlashAttribute("success", count == 0 ? "No new due items to queue. Previously requested reminders are counted once, including removed jobs."
                : "Reminders queued: " + count + ". The worker will send them when Telegram allows.");
        return "redirect:/settings/maintenance-reminders";
    }

    public record QueueResult(int queued, UUID nextRequestId) {}

    @PostMapping(params = "sendNow", headers = "X-Requested-With=XMLHttpRequest", produces = "application/json")
    @ResponseBody
    public QueueResult sendNowAjax(@RequestParam(required = false) UUID requestId) {
        return new QueueResult(feed.queueManualRun(requestId), UUID.randomUUID());
    }

    @GetMapping("/queue-progress")
    @ResponseBody
    public org.springframework.http.ResponseEntity<?> queueProgress() {
        try {
            var progress = reminderWorkerClient.get().uri("/internal/queue-progress").retrieve().body(Map.class);
            return org.springframework.http.ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore()).body(progress);
        } catch (org.springframework.web.client.RestClientException unavailable) {
            return org.springframework.http.ResponseEntity.status(503).build();
        }
    }

    @PostMapping("/queue-control")
    @ResponseBody
    public org.springframework.http.ResponseEntity<?> controlQueue(@RequestParam String action,
                                                                   @RequestParam(required = false) Long reference) {
        if (!Set.of("pause", "start", "remove", "requeue", "clear-history").contains(action)
                || (Set.of("remove", "requeue").contains(action) && (reference == null || reference < 1)))
            return org.springframework.http.ResponseEntity.badRequest().build();
        Map<String, Object> command = new HashMap<>();
        command.put("action", action);
        if (reference != null) command.put("reference", reference);
        try {
            return org.springframework.http.ResponseEntity.ok(reminderWorkerClient.post().uri("/internal/queue-control")
                    .body(command).retrieve().body(Map.class));
        } catch (org.springframework.web.client.HttpClientErrorException.Conflict conflict) {
            return org.springframework.http.ResponseEntity.status(409).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(conflict.getResponseBodyAsString());
        } catch (org.springframework.web.client.RestClientException unavailable) {
            return org.springframework.http.ResponseEntity.status(503).build();
        }
    }

    @GetMapping("/monitor")
    public String monitor(Model model) {
        var now = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh"));
        var rows = feed.upcoming(now);
        pipeline.observe(rows, now.atZone(java.time.ZoneId.of("Asia/Phnom_Penh")).toInstant());
        model.addAttribute("checked", now);
        model.addAttribute("scheduled", rows.stream().filter(r -> r.warning().isEmpty()).toList());
        model.addAttribute("blocked", rows.stream().filter(r -> !r.warning().isEmpty()).toList());
        return "admin/reminder_monitor :: monitor";
    }

    @GetMapping
    public String index(Model model) {
        model.addAttribute("manualRequestId", UUID.randomUUID());
        var schedule = schedules.findById(DriverReminderSchedule.SHARED_ID);
        model.addAttribute("times", schedule.map(s -> List.copyOf(s.slots().keySet())).orElse(List.of()));
        model.addAttribute("usesPreviousSchedules", schedule.isEmpty() && previousSchedules.count() > 0);
        try {
            var all = drivers.all();
            model.addAttribute("preferredPhones", phones.preferredNumbers());
            model.addAttribute("drivers", all.stream().filter(d -> d.warning().isEmpty()
                    && HrDriverDirectory.match(all, d.licensePlate()).warning().isEmpty()).toList());
        } catch (org.springframework.web.server.ResponseStatusException unavailable) {
            model.addAttribute("directoryError", unavailable.getReason());
            model.addAttribute("drivers", List.of());
        }
        return "admin/maintenance_reminders";
    }

    @PostMapping("/preferred-phone")
    @ResponseBody
    public org.springframework.http.ResponseEntity<Void> preferredPhone(@RequestParam Long driverId,
            @RequestParam String plate, @RequestParam String phone) {
        var assignment = HrDriverDirectory.match(drivers.all(), plate);
        var driver = assignment.driver();
        if (!assignment.warning().isEmpty() || !driverId.equals(driver.id()) || (!phone.equals("all") && !driver.phones().contains(phone)))
            return org.springframework.http.ResponseEntity.status(409).build();
        if (phone.equals("all")) phones.deleteById(driverId);
        else phones.save(new DriverReminderPhone(driverId, phone));
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @PostMapping(params = "!sendNow")
    @Transactional
    public String save(@RequestParam(name="dailyTime", required=false) List<String> entries,
                       @RequestParam(required=false) Integer count, @RequestParam(required=false) String mode,
                       RedirectAttributes flash) {
        try {
            var raw = entries == null ? List.<String>of() : entries;
            var times = raw.stream().filter(s -> !s.isBlank()).map(LocalTime::parse).sorted().toList();
            boolean paused = "paused".equals(mode);
            if ((paused && !times.isEmpty()) || ("daily".equals(mode) && times.isEmpty())
                    || (!paused && count == null && entries == null) || (count != null && count != times.size())
                    || times.size() > 24 || new HashSet<>(times).size() != times.size()
                    || times.stream().anyMatch(t -> t.getSecond() != 0 || t.getNano() != 0)) {
                throw new IllegalArgumentException();
            }
            var schedule = schedules.findById(DriverReminderSchedule.SHARED_ID).orElseGet(DriverReminderSchedule::new);
            schedule.replaceTimes(times);
            schedules.save(schedule);
            flash.addFlashAttribute("success", times.isEmpty() ? "Daily reminders paused." : "Daily reminder times saved.");
        } catch (java.time.format.DateTimeParseException | IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", "Choose a different time for each daily reminder.");
        }
        return "redirect:/settings/maintenance-reminders";
    }
}
