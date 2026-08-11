package timdev.timdev.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;

import timdev.timdev.entity.User;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.repository.FatOilServiceRequestRepository;
import timdev.timdev.repository.TruckFatsReportRepository;
import timdev.timdev.repository.TruckOilsReportRepository;
import timdev.timdev.repository.TruckRepository;

class FatOilMonitoringServiceTest {

    private final FatOilMonitoringService service = new FatOilMonitoringService(
            mock(TruckRepository.class),
            mock(TruckFatsReportRepository.class),
            mock(TruckOilsReportRepository.class),
            mock(FatOilServiceRequestRepository.class),
            mock(FatOilTelegramNotificationService.class));

    @Test
    void requiresAReasonBeforeCreatingARequest() {
        assertThatThrownBy(() -> service.createRequest(1L, FatOilRequestType.FATS, new User(), "  ", 500.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Reason is required.");
    }

    @Test
    void limitsReasonLengthToTheDatabaseColumnSize() {
        assertThatThrownBy(() ->
                service.createRequest(1L, FatOilRequestType.OILS, new User(), "x".repeat(1001), 500.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Reason must be 1000 characters or fewer.");
    }

    @Test
    void requiresPositiveKmForNextDestination() {
        assertThatThrownBy(() -> service.createRequest(1L, FatOilRequestType.OILS, new User(), "reason", 0.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("KM for next destination must be greater than 0.");
    }
}
