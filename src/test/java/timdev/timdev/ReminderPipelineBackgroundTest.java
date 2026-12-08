package timdev.timdev;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import timdev.timdev.controller.api.v1.MaintenanceReminderFeed;
import timdev.timdev.controller.api.v1.MaintenanceReminderFeed.Upcoming;
import timdev.timdev.enums.MaintenanceColor;
import timdev.timdev.repository.PipelineObservationRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.integration.envers.enabled=false",
        "maintenance.pipeline.scan-cron=* * * * * *",
        "spring.datasource.url=jdbc:h2:mem:background_pipeline;MODE=MySQL;NON_KEYWORDS=YEAR;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
class ReminderPipelineBackgroundTest {
    @MockitoBean MaintenanceReminderFeed feed;
    @Autowired PipelineObservationRepository observations;

    @Test
    void recordsTransitionsWithoutBrowserRequestsAndRetriesAfterAnOutage() {
        var slot = LocalDateTime.of(2026, 12, 8, 12, 30);
        var ready = new Upcoming("TEST", "Greasing", MaintenanceColor.RED, "Driver", 1200d, 1000d, slot, "");
        var blocked = new Upcoming("TEST", "Greasing", MaintenanceColor.RED, null, 1200d, 1000d, slot, "Missing HR assignment");
        var scans = new AtomicInteger();
        when(feed.upcoming(any())).thenAnswer(call -> switch (scans.incrementAndGet()) {
            case 1, 2 -> List.of(ready);
            case 3 -> throw new IllegalStateException("Simulated HR outage");
            default -> List.of(blocked);
        });
        await().atMost(Duration.ofSeconds(12)).untilAsserted(() ->
                assertThat(observations.findAll(org.springframework.data.domain.Sort.by("id")))
                        .extracting("stage").containsExactly("Upcoming", "Blocked"));
    }
}
