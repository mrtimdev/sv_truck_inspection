package timdev.timdev.service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import timdev.timdev.controller.api.v1.MaintenanceReminderFeed;
import org.springframework.transaction.support.TransactionTemplate;
import timdev.timdev.controller.api.v1.MaintenanceReminderFeed.Upcoming;
import timdev.timdev.entity.PipelineObservation;
import timdev.timdev.repository.PipelineObservationRepository;

@Service
@RequiredArgsConstructor
public class ReminderPipeline {
    private final MaintenanceReminderFeed feed;
    private final PipelineObservationRepository observations;
    private final TransactionTemplate transaction;
    private record Key(String plate, String maintenance) {}

    @Scheduled(cron = "${maintenance.pipeline.scan-cron:0 * * * * *}", zone = "Asia/Phnom_Penh")
    public void recordScheduledSnapshot() {
        var now = ZonedDateTime.now(ZoneId.of("Asia/Phnom_Penh"));
        var rows = feed.upcoming(now.toLocalDateTime());
        observe(rows, now.toInstant());
    }

    // Commit each snapshot before another background or browser scan compares against it.
    public synchronized void observe(List<Upcoming> rows, Instant at) {
        transaction.executeWithoutResult(tx -> {
            var latest = new HashMap<Key, PipelineObservation>();
            for (var event : observations.latestStates()) {
                if (event.getOccurredAt().isAfter(at)) return;
                latest.put(new Key(event.getPlate(), event.getMaintenance()), event);
            }
            for (var row : rows) {
                var old = latest.remove(new Key(row.plate(), row.maintenance()));
                String stage = row.warning().isEmpty() ? "Upcoming" : "Blocked";
                String detail = (row.status().name().equals("RED") ? "Overdue" : "Due soon")
                        + " · " + row.nextTime().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.ENGLISH))
                        + " Phnom Penh · " + (row.warning().isEmpty() ? row.driver() : row.warning());
                if (old == null || !stage.equals(old.getStage()) || !detail.equals(old.getDetail()))
                    observations.save(new PipelineObservation(at, row.plate(), row.maintenance(), stage, detail));
            }
            for (var old : latest.values()) {
                if (!old.getStage().equals("Left monitor"))
                    observations.save(new PipelineObservation(at, old.getPlate(), old.getMaintenance(), "Left monitor",
                            "No longer in the upcoming or blocked list."));
            }
        });
    }
}
