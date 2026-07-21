package timdev.timdev.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class InspectionExpiryAlertTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 7, 17);

    @Test
    void expiredIncludesPastDatesAndToday() {
        assertThat(InspectionExpiryAlert.from(TODAY.minusDays(1), TODAY))
                .isEqualTo(InspectionExpiryAlert.EXPIRED);
        assertThat(InspectionExpiryAlert.from(TODAY, TODAY))
                .isEqualTo(InspectionExpiryAlert.EXPIRED);
    }

    @Test
    void orangeCoversTheNextTenDaysInclusively() {
        assertThat(InspectionExpiryAlert.from(TODAY.plusDays(1), TODAY))
                .isEqualTo(InspectionExpiryAlert.DUE_WITHIN_10_DAYS);
        assertThat(InspectionExpiryAlert.from(TODAY.plusDays(10), TODAY))
                .isEqualTo(InspectionExpiryAlert.DUE_WITHIN_10_DAYS);
    }

    @Test
    void yellowStartsAfterTenDaysAndEndsOneCalendarMonthFromToday() {
        assertThat(InspectionExpiryAlert.from(TODAY.plusDays(11), TODAY))
                .isEqualTo(InspectionExpiryAlert.DUE_WITHIN_ONE_MONTH);
        assertThat(InspectionExpiryAlert.from(TODAY.plusMonths(1), TODAY))
                .isEqualTo(InspectionExpiryAlert.DUE_WITHIN_ONE_MONTH);
        assertThat(InspectionExpiryAlert.from(TODAY.plusMonths(1).plusDays(1), TODAY))
                .isEqualTo(InspectionExpiryAlert.NORMAL);
    }

    @Test
    void missingExpirationDateHasNoAlert() {
        assertThat(InspectionExpiryAlert.from(null, TODAY))
                .isEqualTo(InspectionExpiryAlert.NO_EXPIRY_DATE);
    }
}
