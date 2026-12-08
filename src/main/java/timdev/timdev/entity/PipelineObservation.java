package timdev.timdev.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
@Table(indexes = @Index(columnList = "plate,maintenance,id"))
public class PipelineObservation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Instant occurredAt;
    private String plate;
    private String maintenance;
    private String stage;
    @Column(length = 2048)
    private String detail;

    public PipelineObservation(Instant at, String plate, String maintenance, String stage, String detail) {
        this.occurredAt = at;
        this.plate = plate;
        this.maintenance = maintenance;
        this.stage = stage;
        this.detail = detail;
    }
}
