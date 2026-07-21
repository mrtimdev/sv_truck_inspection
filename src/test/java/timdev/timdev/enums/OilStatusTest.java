package timdev.timdev.enums;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import timdev.timdev.dto.OilChangeTruckStatusSummary;
import timdev.timdev.dto.FatsTruckStatusSummary;

class OilStatusTest {

    @Test
    void classifiesStatusWhenTruckEntersOilChange() {
        assertThat(OilStatus.entryStatusForBalance(-0.01)).isEqualTo(OilStatus.OVERDUE);
        assertThat(OilStatus.entryStatusForBalance(0.0)).isEqualTo(OilStatus.PENDING);
        assertThat(OilStatus.entryStatusForBalance(499.99)).isEqualTo(OilStatus.PENDING);
        assertThat(OilStatus.entryStatusForBalance(500.0)).isEqualTo(OilStatus.SCHEDULED);
        assertThat(OilStatus.entryStatusForBalance(500.01)).isEqualTo(OilStatus.NOT_CHANGED);
        assertThat(OilStatus.entryStatusForBalance(null)).isEqualTo(OilStatus.NOT_CHANGED);
    }

    @Test
    void aggregatesEachTruckByEntryStatus() {
        OilChangeTruckStatusSummary summary = new OilChangeTruckStatusSummary(10L, "3A-1234");
        summary.add(OilStatus.OVERDUE, 2);
        summary.add(OilStatus.PENDING, 3);
        summary.add(OilStatus.SCHEDULED, 1);
        summary.add(OilStatus.NOT_CHANGED, 4);
        summary.add(null, 5);

        assertThat(summary.getOverdue()).isEqualTo(2);
        assertThat(summary.getPending()).isEqualTo(3);
        assertThat(summary.getScheduled()).isEqualTo(1);
        assertThat(summary.getNotChanged()).isEqualTo(4);
        assertThat(summary.getUnknown()).isEqualTo(5);
        assertThat(summary.getTotal()).isEqualTo(15);
    }

    @Test
    void classifiesFatsEntryUsingItsConfiguredThreshold() {
        assertThat(OilStatus.entryStatusForBalance(-1.0, 200.0)).isEqualTo(OilStatus.OVERDUE);
        assertThat(OilStatus.entryStatusForBalance(199.99, 200.0)).isEqualTo(OilStatus.PENDING);
        assertThat(OilStatus.entryStatusForBalance(200.0, 200.0)).isEqualTo(OilStatus.SCHEDULED);
        assertThat(OilStatus.entryStatusForBalance(200.01, 200.0)).isEqualTo(OilStatus.NOT_CHANGED);

        FatsTruckStatusSummary summary = new FatsTruckStatusSummary(20L, "3B-5678");
        summary.add(OilStatus.OVERDUE, 1);
        summary.add(OilStatus.PENDING, 2);
        summary.add(OilStatus.SCHEDULED, 3);
        summary.add(OilStatus.NOT_CHANGED, 4);
        assertThat(summary.getTotal()).isEqualTo(10);
    }
}
