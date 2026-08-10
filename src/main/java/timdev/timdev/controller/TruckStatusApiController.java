package timdev.timdev.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.entity.FatOilServiceRequest;
import timdev.timdev.enums.DeductionStatus;
import timdev.timdev.enums.FatOilRequestStatus;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.repository.FatOilServiceRequestRepository;
import timdev.timdev.repository.TruckFatsReportRepository;
import timdev.timdev.repository.TruckOilsReportRepository;
import timdev.timdev.service.TruckService;

@RestController
@RequestMapping("/api/v1")
public class TruckStatusApiController {

    private static final String API_KEY_HEADER = "x-api-key";
    private static final String OVERDUE = "លើសគីឡូ";
    private static final String DUE = "ដល់គីឡូ";
    private static final String NOT_DUE = "មិនទាន់ដល់គីឡូ";
    private static final Set<String> ALL_STATUS_SORT_FIELDS = Set.of(
            "id", "licensePlate", "modelName", "groupName", "yearOfManufacture", "currentKm");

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

    @GetMapping("/all/truck-statuses")
    public ResponseEntity<?> getAllStatuses(
            @RequestParam(required = false) String licensePlate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "licensePlate") String sortBy,
            @RequestParam(defaultValue = "asc") String direction,
            @RequestHeader(value = API_KEY_HEADER, required = false) String apiKey) {

        ResponseEntity<?> rejected = validateApiKeyRequest(apiKey);
        if (rejected != null) {
            return rejected;
        }

        if (page < 0) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", "page must be 0 or greater"));
        }
        if (size < 1 || size > 200) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", "size must be between 1 and 200"));
        }
        if (!ALL_STATUS_SORT_FIELDS.contains(sortBy)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "sortBy must be one of: " + String.join(", ", ALL_STATUS_SORT_FIELDS)));
        }
        Sort.Direction sortDirection;
        try {
            sortDirection = Sort.Direction.fromString(direction);
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", "direction must be asc or desc"));
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(sortDirection, sortBy));
        Page<Truck> truckPage = licensePlate == null || licensePlate.isBlank()
                ? truckService.getAllWithPageable(pageable)
                : truckService.findByLicensePlateContainingWithPageable(licensePlate.trim(), pageable);

        List<AllTruckStatusItem> data = truckPage.getContent().stream()
                .map(this::toAllTruckStatusItem)
                .toList();
        String nextUrl = truckPage.hasNext() ? allStatusesPageUrl(truckPage.getNumber() + 1) : null;
        String previousUrl = truckPage.hasPrevious() ? allStatusesPageUrl(truckPage.getNumber() - 1) : null;
        PaginationMeta meta = new PaginationMeta(
                truckPage.getTotalElements(),
                truckPage.getNumber(),
                truckPage.getSize(),
                truckPage.getTotalPages(),
                truckPage.getNumberOfElements(),
                truckPage.isFirst(),
                truckPage.isLast(),
                sortBy,
                sortDirection.name().toLowerCase(Locale.ROOT),
                nextUrl,
                previousUrl);

        return ResponseEntity.ok(new AllTruckStatusesResponse(true, data, meta));
    }

    private String allStatusesPageUrl(int page) {
        return ServletUriComponentsBuilder.fromCurrentRequest()
                .replaceQueryParam("page", page)
                .build()
                .encode()
                .toUriString();
    }

    @GetMapping("/statuses")
    public ResponseEntity<?> getSingleStatus(
            @RequestParam String licensePlate,
            @RequestHeader(value = API_KEY_HEADER, required = false) String apiKey) {
        ResponseEntity<?> rejected = validateRequest(apiKey, licensePlate);
        if (rejected != null) {
            return rejected;
        }

        Truck truck = findTruck(licensePlate);
        if (truck == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "success", false,
                    "error", "Truck not found",
                    "licensePlate", licensePlate.trim()));
        }

        return ResponseEntity.ok(new SingleTruckStatusResponse(
                true,
                toAllTruckStatusItem(truck)));
    }

    /**
     * Returns both maintenance statuses for a truck.
     */
    @GetMapping("/truck-statuses")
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
    @GetMapping("/truck-statuses/{type}")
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

    @PostMapping("/truck-statuses/requests/{id}/deduction")
    public ResponseEntity<?> updateDeductionStatus(
            @PathVariable Long id,
            @RequestParam String action,
            @RequestParam(name = "deduction_id") Long deductionId,
            @RequestHeader(value = API_KEY_HEADER, required = false) String apiKey) {
        ResponseEntity<?> rejected = validateApiKeyRequest(apiKey);
        if (rejected != null)
            return rejected;
        if (!"DEDUCTED".equalsIgnoreCase(action)) {
            return ResponseEntity.badRequest().body(Map.of("error", "action must be DEDUCTED"));
        }
        FatOilServiceRequest request = requestRepository.findById(id).orElse(null);
        if (request == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "Request not found"));
        }
        if (!"APPROVED".equals(request.getStatus().name())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Only approved requests can be deducted"));
        }
        request.setDeductionStatus(DeductionStatus.DEDUCTED);
        request.setDeductionDate(LocalDateTime.now());
        request.setDeductionId(deductionId);
        requestRepository.save(request);
        return ResponseEntity.ok(Map.of(
                "success", true,
                "requestId", request.getId(),
                "deductionId", request.getDeductionId(),
                "deductionStatus", request.getDeductionStatus(),
                "deductionDate", request.getDeductionDate()));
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

    private ResponseEntity<?> validateApiKeyRequest(String apiKey) {
        if (apiKey == null || !MessageDigest.isEqual(
                expectedApiKey, apiKey.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid or missing x-api-key"));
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

    private AllTruckStatusItem toAllTruckStatusItem(Truck truck) {
        return new AllTruckStatusItem(
                truck.getId(),
                truck.getLicensePlate(),
                truck.getModelName(),
                truck.getGroupName(),
                parseYear(truck.getYearOfManufacture()),
                truck.getCurrentKm(),
                new MaintenanceResponse(
                        toMaintenanceItem(truck, FatOilRequestType.FATS),
                        toMaintenanceItem(truck, FatOilRequestType.OILS)));
    }

    private MaintenanceItemResponse toMaintenanceItem(Truck truck, FatOilRequestType type) {
        boolean fats = type == FatOilRequestType.FATS;
        double remainingKm = valueOrZero(fats ? truck.getKmFatsBalance() : truck.getKmOilsBalance());
        double warningKm = fats ? fatsWarningKm(truck) : 500.0;
        MaintenanceStatusResponse status = allEndpointStatusFor(remainingKm, warningKm);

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

        return new MaintenanceItemResponse(
                status,
                fats ? truck.getKmForFatsShoot() : truck.getKmForOilsChange(),
                new LastServiceResponse(lastServiceDate, lastServiceKm),
                new NextServiceResponse(nextServiceKm, remainingKm),
                toAllEndpointRequest(truck, type));
    }

    private MaintenanceStatusResponse allEndpointStatusFor(double remainingKm, double warningKm) {
        if (remainingKm < 0) {
            return new MaintenanceStatusResponse("OVERDUE", OVERDUE, "red");
        }
        if (remainingKm <= warningKm) {
            return new MaintenanceStatusResponse("DUE", DUE, "yellow");
        }
        return new MaintenanceStatusResponse("NOT_DUE", NOT_DUE, "white");
    }

    private AllEndpointRequestResponse toAllEndpointRequest(Truck truck, FatOilRequestType type) {
        FatOilServiceRequest request = requestRepository
                .findTopByTruckIdAndTypeAndStatusAndDeductionStatusOrderByCreatedAtDesc(
                        truck.getId(), type, FatOilRequestStatus.APPROVED, DeductionStatus.PENDING)
                .orElse(null);
        if (request == null) {
            return null;
        }
        RequesterResponse requester = request.getRequester() == null
                ? null
                : new RequesterResponse(request.getRequester().getId(), request.getRequester().fullName());
        RequesterResponse approvedBy = request.getApprovedBy() == null
                ? null
                : new RequesterResponse(request.getApprovedBy().getId(), request.getApprovedBy().fullName());
        OffsetDateTime createdAt = request.getCreatedAt() == null
                ? null
                : request.getCreatedAt().atZone(ZoneId.systemDefault()).toOffsetDateTime();
        return new AllEndpointRequestResponse(
                request.getId(),
                request.getStatus().name(),
                request.getLatestReportId(),
                request.getReason(),
                createdAt,
                requester,
                approvedBy,
                new DeductionResponse(
                        request.getDeductionStatus(),
                        request.getDeductionDate() == null
                                ? null
                                : request.getDeductionDate().atZone(ZoneId.systemDefault()).toOffsetDateTime()));
    }

    private Integer parseYear(String year) {
        if (year == null || year.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(year.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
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
        RequestResponse request = toRequest(
                truck,
                fats ? FatOilRequestType.FATS : FatOilRequestType.OILS);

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

    private RequestResponse toRequest(Truck truck, FatOilRequestType type) {
        FatOilServiceRequest request = requestRepository
                .findTopByTruckIdAndTypeAndStatusAndDeductionStatusOrderByCreatedAtDesc(
                        truck.getId(), type, FatOilRequestStatus.APPROVED, DeductionStatus.PENDING)
                .orElse(null);
        if (request == null) {
            return null;
        }
        RequesterResponse requester = request.getRequester() == null
                ? null
                : new RequesterResponse(
                        request.getRequester().getId(),
                        request.getRequester().fullName());
        RequesterResponse approvedBy = request.getApprovedBy() == null
                ? null
                : new RequesterResponse(request.getApprovedBy().getId(), request.getApprovedBy().fullName());
        return new RequestResponse(
                true,
                request.getId(),
                request.getStatus().name(),
                type.name().toLowerCase(Locale.ROOT),
                request.getLatestReportId(),
                request.getCreatedAt(),
                requester,
                request.getReason(),
                approvedBy,
                request.getDeductionStatus(),
                request.getDeductionDate());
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

    private record StatusDisplay(String label, String color) {
    }

    public record AllTruckStatusesResponse(
            boolean success,
            List<AllTruckStatusItem> data,
            PaginationMeta meta) {
    }

    public record SingleTruckStatusResponse(
            boolean success,
            AllTruckStatusItem data) {
    }

    public record AllTruckStatusItem(
            Long id,
            String licensePlate,
            String modelName,
            String groupName,
            Integer yearOfManufacture,
            Double currentKm,
            MaintenanceResponse maintenance) {
    }

    public record MaintenanceResponse(
            MaintenanceItemResponse fats,
            MaintenanceItemResponse oils) {
    }

    public record MaintenanceItemResponse(
            MaintenanceStatusResponse status,
            Double serviceIntervalKm,
            LastServiceResponse lastService,
            NextServiceResponse nextService,
            AllEndpointRequestResponse request) {
    }

    public record MaintenanceStatusResponse(String code, String label, String color) {
    }

    public record LastServiceResponse(LocalDate date, Double km) {
    }

    public record NextServiceResponse(Double km, Double remainingKm) {
    }

    public record AllEndpointRequestResponse(
            Long id,
            String status,
            Long latestReportId,
            String reason,
            OffsetDateTime createdAt,
            RequesterResponse requester,
            RequesterResponse approvedBy,
            DeductionResponse deduction) {
    }

    public record DeductionResponse(DeductionStatus status, OffsetDateTime date) {
    }

    public record PaginationMeta(
            long total,
            int page,
            int size,
            int totalPages,
            int count,
            boolean first,
            boolean last,
            String sortBy,
            String direction,
            String next,
            String previous) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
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
            RequestResponse request) {
    }

    public record RequestResponse(
            boolean requested,
            Long id,
            String status,
            String type,
            Long latestReportId,
            LocalDateTime createdAt,
            RequesterResponse requester,
            String reason,
            RequesterResponse approvedBy,
            DeductionStatus deductionStatus,
            LocalDateTime deductionDate) {
    }

    public record RequesterResponse(Long id, String name) {
    }
}
