package timdev.timdev.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import timdev.timdev.entity.PipelineObservation;
import java.util.List;

public interface PipelineObservationRepository extends JpaRepository<PipelineObservation, Long> {
    @Query("from PipelineObservation o where o.id in (select max(p.id) from PipelineObservation p group by p.plate,p.maintenance)")
    List<PipelineObservation> latestStates();

    interface Event {
        java.time.Instant getOccurredAt();
        String getPlate();
        String getMaintenance();
        String getStage();
        String getDetail();
    }

    @Query("""
        select e.occurredAt as occurredAt,e.plate as plate,e.maintenance as maintenance,e.stage as stage,e.detail as detail
        from (
        select o.occurredAt as occurredAt,o.plate as plate,o.maintenance as maintenance,o.stage as stage,
               o.detail as detail, concat('o',cast(o.id as String)) as tie
        from PipelineObservation o where (:plate='' or o.plate=:plate)
        union all
        select a.occurredAt as occurredAt,a.plate as plate,
               case when a.maintenance='Shoot fats' then 'Greasing' else 'Engine Oil' end as maintenance,
               a.outcome as stage,a.detail as detail,concat('a',cast(a.id as String)) as tie
        from ReminderAttempt a where (:plate='' or a.plate=:plate)
        ) e order by e.occurredAt desc, e.tie desc
        """)
    org.springframework.data.domain.Slice<Event> timeline(String plate, Pageable pageable);
}
