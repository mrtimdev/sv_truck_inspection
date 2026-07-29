package timdev.timdev.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.entity.FatOilServiceRequest;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.repository.FatOilServiceRequestRepository;
import timdev.timdev.repository.TruckFatsReportRepository;
import timdev.timdev.repository.TruckOilsReportRepository;
import timdev.timdev.service.TruckService;

@RestController
public class TruckStatusApiController {

    private static final String API_KEY_HEADER = "x-api-key";
    private static final String OVERDUE = "លើសគីឡូ";
    private static final String DUE = "ដល់គីឡូ";
    private static final String NOT_DUE = "មិនទាន់ដល់គីឡូ";

    private final TruckService truckService;
    private final TruckFatsReportRepository fatsReportRepository;
    private final TruckOilsReportRepository oilsReportRepository;
    private final FatOilServiceRequestRepository requestRepository;
    private final byte[] expectedApiKey;

    public TruckStatusApiController(
            TruckService truckService,
            TruckFatsReportRepository fatsReportRepository,
            TruckOilsReportRepository oilsReportRepository,
            FatOilServiceRequestRepository requestRepository,
            @Value("${truck-status.api-key}") String apiKey) {
        this.truckService = truckService;
        this.fatsReportRepository = fatsReportRepository;
        this.oilsReportRepository = oilsReportRepository;
        this.requestRepository = requestRepository;
        this.expectedApiKey = apiKey.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Returns both maintenance statuses for a truck.
     */
    @GetMapping("/api/v1/truck-statuses")
    public ResponseEntity<?> getStatuses(
            @RequestParam String licensePlate,
            @RequestHeader(value = API_KEY_HEADER, required = false) String apiKey) {
        ResponseEntity<?> rejected = validateRequest(apiKey, licensePlate);
        if (rejected != null) {
            return rejected;
        }

        Truck truck = findTruck(licensePlate);
        if (truck == null) {
            return notFound(licensePlate);
        }
        return ResponseEntity.ok(List.of(toStatus(truck, "fats"), toStatus(truck, "oils")));
    }

    /**
     * Returns one maintenance status. Supported types are "fats" and "oils".
     */
    @GetMapping("/api/v1/truck-statuses/{type}")
    public ResponseEntity<?> getStatus(
            @PathVariable String type,
            @RequestParam String licensePlate,
            @RequestHeader(value = API_KEY_HEADER, required = false) String apiKey) {
        ResponseEntity<?> rejected = validateRequest(apiKey, licensePlate);
        if (rejected != null) {
            return rejected;
        }

        String normalizedType = type.toLowerCase(Locale.ROOT);
        if (!normalizedType.equals("fats") && !normalizedType.equals("oils")) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "type must be either 'fats' or 'oils'"));
        }

        Truck truck = findTruck(licensePlate);
        if (truck == null) {
            return notFound(licensePlate);
        }
        return ResponseEntity.ok(toStatus(truck, normalizedType));
    }

    private ResponseEntity<?> validateRequest(String apiKey, String licensePlate) {
        if (apiKey == null || !MessageDigest.isEqual(
                expectedApiKey, apiKey.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid or missing x-api-key"));
        }
        if (licensePlate == null || licensePlate.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "licensePlate is required"));
        }
        return null;
    }

    private Truck findTruck(String licensePlate) {
        return truckService.findByLicensePlate(licensePlate.trim()).orElse(null);
    }

    private ResponseEntity<Map<String, String>> notFound(String licensePlate) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "Truck not found", "licensePlate", licensePlate.trim()));
    }

    private TruckStatusResponse toStatus(Truck truck, String type) {
        boolean fats = type.equals("fats");
        double balance = valueOrZero(fats ? truck.getKmFatsBalance() : truck.getKmOilsBalance());
        double warningKm = fats ? fatsWarningKm(truck) : 500.0;
        StatusDisplay display = statusFor(balance, warningKm);

        TruckFatsReport fatsReport = fats
                ? fatsReportRepository.findTopByTruckIdOrderByIdDesc(truck.getId())
                        .orElse(truck.getLastFatsReport())
                : null;
        TruckOilsReport oilsReport = fats
                ? null
                : oilsReportRepository.findTopByTruckIdOrderByIdDesc(truck.getId())
                        .orElse(truck.getLastOilsReport());

        LocalDate lastServiceDate = fats
                ? (fatsReport == null ? null : fatsReport.getDate())
                : (oilsReport == null ? null : oilsReport.getDate());
        Double lastServiceKm = fats
                ? (fatsReport == null ? null : fatsReport.getDistanceKm())
                : (oilsReport == null ? null : oilsReport.getDistanceKm());
        Double nextServiceKm = fats
                ? (fatsReport == null ? truck.getKmForFatsShoot() : fatsReport.getNextRange())
                : (oilsReport == null ? truck.getKmForOilsChange() : oilsReport.getNextRange());
        long latestReportId = fats
                ? (fatsReport == null || fatsReport.getId() == null ? 0L : fatsReport.getId())
                : (oilsReport == null || oilsReport.getId() == null ? 0L : oilsReport.getId());
        RequestResponse request = toRequest(
                truck,
                fats ? FatOilRequestType.FATS : FatOilRequestType.OILS,
                latestReportId);

        return new TruckStatusResponse(
                type,
                display.label(),
                display.color(),
                truck.getLicensePlate(),
                truck.getModelName(),
                truck.getGroupName(),
                truck.getYearOfManufacture(),
                fats ? truck.getKmForFatsShoot() : truck.getKmForOilsChange(),
                truck.getCurrentKm(),
                lastServiceDate,
                lastServiceKm,
                nextServiceKm,
                balance,
                request);
    }

    private RequestResponse toRequest(Truck truck, FatOilRequestType type, long latestReportId) {
        FatOilServiceRequest request = requestRepository
                .findTopByTruckIdAndTypeAndLatestReportIdOrderByCreatedAtDesc(
                        truck.getId(), type, latestReportId)
                .orElse(null);
        if (request == null) {
            return new RequestResponse(
                    false,
                    null,
                    "NOT_REQUESTED",
                    type.name().toLowerCase(Locale.ROOT),
                    latestReportId,
                    null,
                    null,
                    null);
        }
        RequesterResponse requester = request.getRequester() == null
                ? null
                : new RequesterResponse(
                        request.getRequester().getId(),
                        request.getRequester().fullName());
        return new RequestResponse(
                true,
                request.getId(),
                request.getStatus().name(),
                type.name().toLowerCase(Locale.ROOT),
                request.getLatestReportId(),
                request.getCreatedAt(),
                requester,
                request.getReason());
    }

    private StatusDisplay statusFor(double balance, double warningKm) {
        if (balance < 0) {
            return new StatusDisplay(OVERDUE, "red");
        }
        if (balance <= warningKm) {
            return new StatusDisplay(DUE, "yellow");
        }
        return new StatusDisplay(NOT_DUE, "white");
    }

    private double fatsWarningKm(Truck truck) {
        double interval = valueOrZero(truck.getKmForFatsShoot());
        return interval == 2500.0 || interval == 3500.0 ? 200.0 : 500.0;
    }

    private double valueOrZero(Double value) {
        return value == null ? 0.0 : value;
    }

    private record StatusDisplay(String label, String color) {}

    public record TruckStatusResponse(
            String type,
            String status,
            String statusColor,
            String licensePlate,
            String modelName,
            String groupName,
            String yearOfManufacture,
            Double serviceIntervalKm,
            Double currentKm,
            LocalDate lastServiceDate,
            Double lastServiceKm,
            Double nextServiceKm,
            Double remainingKm,
            RequestResponse request) {}

    public record RequestResponse(
            boolean requested,
            Long id,
            String status,
            String type,
            Long latestReportId,
            LocalDateTime createdAt,
            RequesterResponse requester,
            String reason) {}

    public record RequesterResponse(Long id, String name) {}
}
