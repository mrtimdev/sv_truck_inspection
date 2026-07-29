package timdev.timdev.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import timdev.timdev.controller.TruckStatusApiController.TruckStatusResponse;
import timdev.timdev.entity.FatOilServiceRequest;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.repository.FatOilServiceRequestRepository;
import timdev.timdev.repository.TruckFatsReportRepository;
import timdev.timdev.repository.TruckOilsReportRepository;
import timdev.timdev.service.TruckService;

@ExtendWith(MockitoExtension.class)
class TruckStatusApiControllerTest {

    @Mock
    private TruckService truckService;
    @Mock
    private TruckFatsReportRepository fatsReportRepository;
    @Mock
    private TruckOilsReportRepository oilsReportRepository;
    @Mock
    private FatOilServiceRequestRepository requestRepository;

    private TruckStatusApiController controller;

    @BeforeEach
    void setUp() {
        controller = new TruckStatusApiController(
                truckService,
                fatsReportRepository,
                oilsReportRepository,
                requestRepository,
                "1234567890abcdef");
    }

    @Test
    void rejectsRequestsWithoutTheApiKey() {
        ResponseEntity<?> response = controller.getStatuses("3F-2414", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void returnsRedWhenFatsServiceIsOverdue() {
        Truck truck = truck("3F-2414", 1_050.0);
        TruckFatsReport report = new TruckFatsReport();
        report.setNextRange(1_000.0);
        report.setDistanceKm(500.0);
        truck.setTruckFatsReports(java.util.List.of(report));
        truck.setLastFatsReport(report);
        when(truckService.findByLicensePlate("3F-2414")).thenReturn(Optional.of(truck));

        ResponseEntity<?> response =
                controller.getStatus("fats", " 3F-2414 ", "1234567890abcdef");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        TruckStatusResponse body = (TruckStatusResponse) response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.type()).isEqualTo("fats");
        assertThat(body.status()).isEqualTo("លើសគីឡូ");
        assertThat(body.statusColor()).isEqualTo("red");
        assertThat(body.remainingKm()).isEqualTo(-50.0);
        assertThat(body.request().requested()).isFalse();
        assertThat(body.request().status()).isEqualTo("NOT_REQUESTED");
    }

    @Test
    void returnsTheRequestForTheLatestFatsReportCycle() {
        Truck truck = truck("3B-6180", 1_050.0);
        truck.setId(10L);
        TruckFatsReport report = new TruckFatsReport();
        report.setId(20L);
        report.setNextRange(1_000.0);
        report.setDistanceKm(500.0);
        truck.setTruckFatsReports(java.util.List.of(report));
        truck.setLastFatsReport(report);

        FatOilServiceRequest request = new FatOilServiceRequest();
        request.setId(99L);
        request.setTruck(truck);
        request.setType(FatOilRequestType.FATS);
        request.setLatestReportId(20L);
        request.setReason("Mileage reached the service threshold.");

        when(truckService.findByLicensePlate("3B-6180")).thenReturn(Optional.of(truck));
        when(fatsReportRepository.findTopByTruckIdOrderByIdDesc(10L)).thenReturn(Optional.of(report));
        when(requestRepository.findTopByTruckIdAndTypeAndLatestReportIdOrderByCreatedAtDesc(
                10L, FatOilRequestType.FATS, 20L)).thenReturn(Optional.of(request));

        ResponseEntity<?> response =
                controller.getStatus("fats", "3B-6180", "1234567890abcdef");

        TruckStatusResponse body = (TruckStatusResponse) response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.request().requested()).isTrue();
        assertThat(body.request().id()).isEqualTo(99L);
        assertThat(body.request().status()).isEqualTo("PENDING");
        assertThat(body.request().type()).isEqualTo("fats");
        assertThat(body.request().latestReportId()).isEqualTo(20L);
        assertThat(body.request().reason()).isEqualTo("Mileage reached the service threshold.");
    }

    @Test
    void rejectsUnknownStatusType() {
        ResponseEntity<?> response =
                controller.getStatus("water", "3F-2414", "1234567890abcdef");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private Truck truck(String licensePlate, double currentKm) {
        Truck truck = new Truck();
        truck.setLicensePlate(licensePlate);
        truck.setCurrentKm(currentKm);
        truck.setKmForFatsShoot(2_500.0);
        truck.setKmForOilsChange(5_000.0);
        return truck;
    }
}
