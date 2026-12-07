package timdev.timdev.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(indexes = {@Index(columnList="occurredAt"), @Index(columnList="plate,maintenance,status")})
public class ReminderAttempt {
    @Id @NotNull
    private java.util.UUID id;
    @NotBlank @Size(max=250)
    private String reminderKey;
    @NotNull
    private Instant occurredAt;
    @NotBlank @Size(max=255)
    private String plate;
    @NotNull @Pattern(regexp="Shoot fats|Change oils")
    private String maintenance;
    @NotNull @Pattern(regexp="RED|YELLOW")
    private String status;
    @NotNull @Pattern(regexp="Sent|Failed|Warning")
    private String outcome;
    @NotBlank @Size(max=4096) @Column(length=4096)
    private String detail;

    private Boolean receiptTracked;
    private Instant seenConfirmedAt;
    private Boolean confirmedByReply;

    public String receiptLabel() {
        if (seenConfirmedAt != null) {
            String label = Boolean.TRUE.equals(confirmedByReply) ? "Driver replied" : "Seen confirmed";
            return label + " · " + java.time.format.DateTimeFormatter.ofPattern("dd MMM HH:mm", java.util.Locale.ENGLISH)
                    .withZone(java.time.ZoneId.of("Asia/Phnom_Penh")).format(seenConfirmedAt);
        }
        return Boolean.TRUE.equals(receiptTracked) ? "Awaiting read receipt" : "Read status unknown";
    }

    public String localTime() {
        String pattern = detail != null && detail.startsWith("Imported delivery receipt.")
                ? "dd MMM yyyy '· date only'" : "dd MMM yyyy · hh:mm:ss a";
        return java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.ENGLISH)
                .withZone(java.time.ZoneId.of("Asia/Phnom_Penh")).format(occurredAt);
    }
}
