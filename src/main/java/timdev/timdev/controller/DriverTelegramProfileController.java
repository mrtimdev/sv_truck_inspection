package timdev.timdev.controller;

import java.util.Map;
import java.util.UUID;
import timdev.timdev.repository.ReminderAttemptRepository;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import timdev.timdev.service.HrDriverDirectory;

@RestController
@RequestMapping("/settings/maintenance-reminders")
public class DriverTelegramProfileController {
    private final HrDriverDirectory directory;
    private final ReminderAttemptRepository attempts;
    private final RestClient worker;
    public DriverTelegramProfileController(HrDriverDirectory directory, ReminderAttemptRepository attempts,
            RestClient reminderWorkerClient) {
        this.directory = directory;
        this.attempts = attempts;
        this.worker = reminderWorkerClient;
    }

    public record Profile(String status, String name, String username, String photo, String chatUrl) {
        static Profile message(String text) { return new Profile(text, null, null, null, null); }
    }

    @PostMapping("/driver-profile")
    public ResponseEntity<Profile> lookup(@RequestParam String plate, @RequestParam(required=false) Long driverId,
                                          @RequestParam(required=false) String phone,
                                          @RequestParam(defaultValue="false") boolean cachedOnly) {
        var assignment = HrDriverDirectory.match(directory.all(), plate);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(profileFor(assignment, driverId, phone, cachedOnly));
    }

    private Profile profileFor(HrDriverDirectory.Assignment assignment, Long driverId, String requestedPhone, boolean cachedOnly) {
        var driver = assignment.driver();
        Profile profile;
        if (!assignment.warning().isEmpty()) {
            profile = Profile.message(assignment.warning());
        } else if (driverId != null && !driverId.equals(driver.id())) {
            profile = Profile.message("Truck assignment changed. Refresh the page.");
        } else if (requestedPhone != null && !driver.phones().contains(requestedPhone)) {
            profile = Profile.message("Driver phone numbers changed. Refresh the page.");
        } else {
            String phone = requestedPhone == null ? driver.phone() : requestedPhone;
            try {
                profile = worker.post().uri("/internal/driver-profile")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .body(Map.of("phone", phone, "cachedOnly", cachedOnly)).retrieve().body(Profile.class);
                if (profile != null && ("Telegram account found".equals(profile.status()) || "Saved Telegram profile".equals(profile.status()))) {
                    String username = profile.username();
                    String address = username != null && username.matches("[A-Za-z0-9_]+") ? username : phone;
                    profile = new Profile(profile.status(), profile.name(), username, profile.photo(), "https://t.me/" + address);
                }
            } catch (RestClientResponseException e) {
                profile = Profile.message(switch (e.getStatusCode().value()) {
                    case 401, 403 -> "The console denied the profile request. Check the shared reminder token and console access settings.";
                    case 404 -> "Profile endpoint missing. Check the Spring worker port and the installed console version.";
                    default -> "The console returned HTTP " + e.getStatusCode().value() + " during profile lookup.";
                });
            } catch (RestClientException e) {
                profile = Profile.message("Could not read the profile from the console. Check its service status and the Spring worker port.");
            }
        }
        return profile;
    }

    public record Header(String driver, String employeeCode, String phone, String assignmentStatus,
                         Profile telegram, Long lastPeer, String lastTime) {}

    @PostMapping("/history/driver-header")
    public ResponseEntity<Header> header(@RequestParam String plate) {
        HrDriverDirectory.Assignment assignment;
        try {
            assignment = HrDriverDirectory.match(directory.all(), plate);
        } catch (org.springframework.web.server.ResponseStatusException unavailable) {
            assignment = new HrDriverDirectory.Assignment(null, "HR directory unavailable");
        }
        var driver = assignment.driver();
        boolean current = driver != null && driver.isCurrentFor(plate);
        var profile = profileFor(assignment, null, null, true);
        Long peer = null;
        String time = null;
        if (profile == null || profile.chatUrl() == null) {
            var last = attempts.findFirstByPlateAndOutcomeAndReceiptTrackedTrueOrderByOccurredAtDescIdDesc(plate, "Sent");
            if (last.isPresent()) {
                try {
                    var location = locationFor(last.get().getReminderKey(), true);
                    if (location != null && location.peer() != null && location.peer() > 0) {
                        peer = location.peer();
                        time = last.get().localTime();
                        var saved = location.profile();
                        if (saved != null) {
                            profile = new Profile("Last recorded Telegram recipient", saved.name(), saved.username(),
                                    saved.photo(), "https://web.telegram.org/k/#" + peer);
                        }
                    }
                } catch (RestClientException unavailable) {
                    // HR information remains available when the receipt store is offline.
                }
            }
        }
        String name = current ? driver.latinName() : null;
        if (current && (name == null || name.isBlank())) name = driver.name();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Header(name,
                current ? driver.employeeCode() : null, current ? driver.phone() : null,
                assignment.warning(), profile, peer, time));
    }

    public record MessageLocation(Long peer, Integer message, Profile profile) {}

    @GetMapping("/history/attempts/{id}/telegram-message")
    public ResponseEntity<MessageLocation> message(@PathVariable UUID id) {
        var attempt = attempts.findById(id).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND));
        MessageLocation location = null;
        if ("Sent".equals(attempt.getOutcome())) {
            try {
                location = locationFor(attempt.getReminderKey(), false);
            } catch (RestClientException unavailable) {
                return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).build();
            }
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(location);
    }

    private MessageLocation locationFor(String key, boolean includeProfile) {
        return worker.post().uri("/internal/reminder-message")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .body(Map.of("reminderKey", key, "includeProfile", includeProfile)).retrieve().body(MessageLocation.class);
    }
}
