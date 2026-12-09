package timdev.timdev.repository;

import java.util.List;
import java.time.Instant;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import timdev.timdev.entity.ReminderAttempt;

public interface ReminderAttemptRepository extends JpaRepository<ReminderAttempt, java.util.UUID> {
    java.util.Optional<ReminderAttempt> findFirstByPlateAndOutcomeAndReceiptTrackedTrueOrderByOccurredAtDescIdDesc(String plate, String outcome);

    @Query("select distinct a.reminderKey from ReminderAttempt a where a.reminderKey in :keys and a.outcome in ('Sent', 'Failed')")
    java.util.Set<String> completedManualKeys(List<String> keys);

    String FILTER = " from ReminderAttempt a where (:plate='' or a.plate=:plate) "
            + "and (:maintenance='' or a.maintenance=:maintenance) and (:status='' or a.status=:status) "
            + "and (:outcome='' or a.outcome=:outcome) and a.occurredAt >= :start and a.occurredAt < :end ";

    @Query("select a" + FILTER + "order by a.occurredAt desc, a.id desc")
    Page<ReminderAttempt> attempts(String plate, String maintenance, String status, String outcome,
                                   Instant start, Instant end, Pageable pageable);

    @org.springframework.data.jpa.repository.QueryHints(@jakarta.persistence.QueryHint(name="org.hibernate.fetchSize", value="250"))
    @Query("select a" + FILTER + "order by a.occurredAt desc, a.id desc")
    java.util.stream.Stream<ReminderAttempt> exportAttempts(String plate, String maintenance, String status, String outcome,
                                                           Instant start, Instant end);

    interface Totals {
        String getPlate();
        String getMaintenance();
        String getStatus();
        long getReminders();
        long getSent();
        long getFailed();
        long getWarnings();
    }

    @Query("select a.plate as plate, a.maintenance as maintenance, a.status as status, "
            + "count(distinct a.reminderKey) as reminders, "
            + "sum(case when a.outcome='Sent' then 1 else 0 end) as sent, "
            + "sum(case when a.outcome='Failed' then 1 else 0 end) as failed, sum(case when a.outcome='Warning' then 1 else 0 end) as warnings" + FILTER
            + "group by a.plate, a.maintenance, a.status order by a.plate, a.maintenance, a.status")
    List<Totals> totals(String plate, String maintenance, String status, String outcome, Instant start, Instant end);

    @Query("select distinct a.plate from ReminderAttempt a order by a.plate")
    List<String> plates();
}
