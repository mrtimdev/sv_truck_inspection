package timdev.timdev.entity;

import jakarta.persistence.*;
import java.util.*;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class DriverReminderSchedule {
    public static final long SHARED_ID = 1L;

    @Id
    private Long id = SHARED_ID;
    private LocalTime dailyTime;
    // Existing schedules retain their original delivery keys until edited.
    private String deliveryRevision;

    @ElementCollection(fetch = FetchType.EAGER)
    @MapKeyColumn(name = "slot_time")
    @Column(name = "slot_revision", nullable = false)
    private Map<LocalTime, String> additionalTimes = new HashMap<>();

    public SortedMap<LocalTime, String> slots() {
        var slots = new TreeMap<>(additionalTimes);
        if (dailyTime != null) slots.put(dailyTime, deliveryRevision == null ? "" : deliveryRevision);
        return slots;
    }

    public void replaceTimes(List<LocalTime> times) {
        var previous = slots();
        additionalTimes.clear();
        dailyTime = null;
        deliveryRevision = null;
        for (LocalTime time : times) {
            String revision = previous.get(time);
            if (revision == null) revision = UUID.randomUUID().toString();
            if (dailyTime == null) {
                dailyTime = time;
                deliveryRevision = revision;
            } else {
                additionalTimes.put(time, revision);
            }
        }
    }
}
