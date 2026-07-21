package timdev.timdev.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import timdev.timdev.enums.InspectionExpiryAlert;

class InspectionsWebControllerFilterTest {

    @Test
    void parsesEverySupportedExpiryFilter() {
        assertThat(InspectionsWebController.parseExpiryAlert("EXPIRED"))
                .isEqualTo(InspectionExpiryAlert.EXPIRED);
        assertThat(InspectionsWebController.parseExpiryAlert("due_within_10_days"))
                .isEqualTo(InspectionExpiryAlert.DUE_WITHIN_10_DAYS);
        assertThat(InspectionsWebController.parseExpiryAlert("DUE_WITHIN_ONE_MONTH"))
                .isEqualTo(InspectionExpiryAlert.DUE_WITHIN_ONE_MONTH);
        assertThat(InspectionsWebController.parseExpiryAlert("NORMAL"))
                .isEqualTo(InspectionExpiryAlert.NORMAL);
        assertThat(InspectionsWebController.parseExpiryAlert("NO_EXPIRY_DATE"))
                .isEqualTo(InspectionExpiryAlert.NO_EXPIRY_DATE);
    }

    @Test
    void ignoresEmptyOrInvalidExpiryFilters() {
        assertThat(InspectionsWebController.parseExpiryAlert(null)).isNull();
        assertThat(InspectionsWebController.parseExpiryAlert(" ")).isNull();
        assertThat(InspectionsWebController.parseExpiryAlert("unknown")).isNull();
    }

    @Test
    void parsesPageSizeSafely() {
        assertThat(InspectionsWebController.parsePageSize("10")).isEqualTo(10);
        assertThat(InspectionsWebController.parsePageSize("all")).isEqualTo(50);
        assertThat(InspectionsWebController.parsePageSize("invalid")).isEqualTo(50);
        assertThat(InspectionsWebController.parsePageSize("0")).isEqualTo(50);
    }
}
