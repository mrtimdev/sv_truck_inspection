package timdev.timdev.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.AllArgsConstructor;
import timdev.timdev.dto.FatOilMonitoringRow;
import timdev.timdev.entity.FatOilServiceRequest;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.entity.User;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.enums.FatOilRequestStatus;
import timdev.timdev.repository.FatOilServiceRequestRepository;
import timdev.timdev.repository.TruckFatsReportRepository;
import timdev.timdev.repository.TruckOilsReportRepository;
import timdev.timdev.repository.TruckRepository;

@Service
@AllArgsConstructor
public class FatOilMonitoringService {

    private final TruckRepository truckRepository;
    private final TruckFatsReportRepository fatsReportRepository;
    private final TruckOilsReportRepository oilsReportRepository;
    private final FatOilServiceRequestRepository requestRepository;
    private final FatOilTelegramNotificationService telegramNotificationService;

    @Transactional(readOnly = true)
    public List<FatOilMonitoringRow> getAlertRows(String licensePlate) {
        List<FatOilMonitoringRow> rows = new ArrayList<>();
        List<Truck> trucks = licensePlate == null || licensePlate.isBlank()
                ? truckRepository.findAll()
                : truckRepository.findByLicensePlateContainingIgnoreCase(licensePlate.trim());
        for (Truck truck : trucks) {
            addFatsRow(rows, truck);
            addOilsRow(rows, truck);
        }
        rows.sort(Comparator
                .comparing(FatOilMonitoringRow::isRed).reversed()
                .thenComparing(row -> row.truck().getLicensePlate())
                .thenComparing(FatOilMonitoringRow::type));
        return rows;
    }

    @Transactional(readOnly = true)
    public List<FatOilServiceRequest> getRecentRequests() {
        return requestRepository.findAllByOrderByCreatedAtDesc().stream().limit(10).toList();
    }

    @Transactional(readOnly = true)
    public List<FatOilServiceRequest> getRequestReport(
            String licensePlate,
            FatOilRequestType type,
            FatOilRequestStatus status,
            LocalDate fromDate,
            LocalDate toDate) {
        String normalizedPlate = licensePlate == null ? "" : licensePlate.trim().toLowerCase();
        LocalDateTime from = fromDate == null ? null : fromDate.atStartOfDay();
        LocalDateTime toExclusive = toDate == null ? null : toDate.plusDays(1).atStartOfDay();
        return requestRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(request -> normalizedPlate.isEmpty()
                        || request.getTruck().getLicensePlate().toLowerCase().contains(normalizedPlate))
                .filter(request -> type == null || request.getType() == type)
                .filter(request -> status == null || request.getStatus() == status)
                .filter(request -> from == null || !request.getCreatedAt().isBefore(from))
                .filter(request -> toExclusive == null || request.getCreatedAt().isBefore(toExclusive))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<FatOilServiceRequest> findRequestById(Long id) {
        return requestRepository.findById(id);
    }

    @Transactional
    public void approveRequest(Long requestId, User approver, String comment) {
        String normalizedComment = comment == null || comment.isBlank() ? null : comment.trim();
        if (normalizedComment != null && normalizedComment.length() > 1000) {
            throw new IllegalArgumentException("Approval comment must be 1000 characters or fewer.");
        }
        FatOilServiceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found."));
        if (request.getStatus() != FatOilRequestStatus.PENDING) {
            throw new IllegalStateException("This request has already been decided.");
        }
        request.approve(approver, normalizedComment);
        request.setUpdatedBy(approver);
        requestRepository.save(request);
        telegramNotificationService.notifyApproved(request);
    }

    @Transactional
    public void rejectRequest(Long requestId, User rejector, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Reason is required.");
        }
        if (reason.trim().length() > 1000) {
            throw new IllegalArgumentException("Reason must be 1000 characters or fewer.");
        }
        FatOilServiceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found."));
        if (request.getStatus() != FatOilRequestStatus.PENDING) {
            throw new IllegalStateException("This request has already been decided.");
        }
        request.reject(rejector, reason.trim());
        request.setUpdatedBy(rejector);
        requestRepository.save(request);
        telegramNotificationService.notifyRejected(request);
    }

    @Transactional
    public boolean createRequest(Long truckId, FatOilRequestType type, User requester, String reason,
            Double kmForNextDestination) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Reason is required.");
        }
        if (reason.trim().length() > 1000) {
            throw new IllegalArgumentException("Reason must be 1000 characters or fewer.");
        }
        validateKmForNextDestination(kmForNextDestination);
        Truck truck = truckRepository.findById(truckId)
                .orElseThrow(() -> new IllegalArgumentException("Truck not found."));
        FatOilMonitoringRow current = rowFor(truck, type);
        if (current == null) {
            throw new IllegalStateException("Truck is no longer in yellow or red status.");
        }
        if (current.requested()) {
            return false;
        }

        FatOilServiceRequest request = new FatOilServiceRequest();
        request.setTruck(truck);
        request.setType(type);
        request.setLatestReportId(current.latestReportId());
        request.setRequester(requester);
        request.setReason(reason.trim());
        request.setKmForNextDestination(kmForNextDestination);
        requestRepository.saveAndFlush(request);
        telegramNotificationService.notifyRequested(request);
        return true;
    }

    @Transactional
    public void updateRequest(Long requestId, User user, String reason, Double kmForNextDestination) {
        String normalizedReason = validateReason(reason);
        validateKmForNextDestination(kmForNextDestination);
        FatOilServiceRequest request = editableRequest(requestId, user);
        request.setReason(normalizedReason);
        request.setKmForNextDestination(kmForNextDestination);
        request.setUpdatedBy(user);
        requestRepository.saveAndFlush(request);
        telegramNotificationService.notifyUpdated(request);
    }

    @Transactional
    public void deleteRequest(Long requestId, User user) {
        FatOilServiceRequest request = editableRequest(requestId, user);
        telegramNotificationService.notifyDeleted(request, user);
        requestRepository.delete(request);
    }

    private FatOilServiceRequest editableRequest(Long requestId, User user) {
        FatOilServiceRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found."));
        if (request.getStatus() != FatOilRequestStatus.PENDING) {
            throw new IllegalStateException("Only pending requests can be changed.");
        }
        if (user == null || request.getRequester() == null
                || !request.getRequester().getId().equals(user.getId())) {
            throw new IllegalStateException("You can only change your own request.");
        }
        return request;
    }

    private String validateReason(String reason) {
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Reason is required.");
        if (reason.trim().length() > 1000) throw new IllegalArgumentException("Reason must be 1000 characters or fewer.");
        return reason.trim();
    }

    private void validateKmForNextDestination(Double km) {
        if (km == null || !Double.isFinite(km) || km <= 0) {
            throw new IllegalArgumentException("KM for next destination must be greater than 0.");
        }
    }

    private FatOilMonitoringRow rowFor(Truck truck, FatOilRequestType type) {
        List<FatOilMonitoringRow> rows = new ArrayList<>(1);
        if (type == FatOilRequestType.FATS) {
            addFatsRow(rows, truck);
        } else {
            addOilsRow(rows, truck);
        }
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void addFatsRow(List<FatOilMonitoringRow> rows, Truck truck) {
        double balance = valueOrZero(truck.getKmFatsBalance());
        Double threshold = fatsWarningKm(truck);
        if (threshold == null) {
            return;
        }
        if (balance > threshold) {
            return;
        }
        TruckFatsReport latest = fatsReportRepository.findTopByTruckIdOrderByIdDesc(truck.getId()).orElse(null);
        long latestReportId = latest == null ? 0L : latest.getId();
        rows.add(new FatOilMonitoringRow(
                truck,
                FatOilRequestType.FATS,
                balance < threshold ? "red" : "yellow",
                balance,
                truck.getKmForFatsShoot(),
                latestReportId,
                latest == null ? null : latest.getDate(),
                requestStatus(truck.getId(), FatOilRequestType.FATS, latestReportId)));
    }

    private void addOilsRow(List<FatOilMonitoringRow> rows, Truck truck) {
        double balance = valueOrZero(truck.getKmOilsBalance());
        if (balance > 500.0) {
            return;
        }
        TruckOilsReport latest = oilsReportRepository.findTopByTruckIdOrderByIdDesc(truck.getId()).orElse(null);
        long latestReportId = latest == null ? 0L : latest.getId();
        rows.add(new FatOilMonitoringRow(
                truck,
                FatOilRequestType.OILS,
                balance < 0 || Double.compare(balance, 500.0) == 0 ? "red" : "yellow",
                balance,
                truck.getKmForOilsChange(),
                latestReportId,
                latest == null ? null : latest.getDate(),
                requestStatus(truck.getId(), FatOilRequestType.OILS, latestReportId)));
    }

    private FatOilRequestStatus requestStatus(Long truckId, FatOilRequestType type, Long latestReportId) {
        return requestRepository.findTopByTruckIdAndTypeAndLatestReportIdOrderByCreatedAtDesc(
                truckId, type, latestReportId).map(FatOilServiceRequest::getStatus).orElse(null);
    }

    private Double fatsWarningKm(Truck truck) {
        double interval = valueOrZero(truck.getKmForFatsShoot());
        if (Double.compare(interval, 4000.0) == 0) {
            return 500.0;
        }
        if (Double.compare(interval, 2500.0) == 0 || Double.compare(interval, 3500.0) == 0) {
            return 200.0;
        }
        return null;
    }

    private double valueOrZero(Double value) {
        return value == null ? 0.0 : value;
    }
}
