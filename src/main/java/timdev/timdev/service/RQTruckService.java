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
import timdev.timdev.dto.RQTruckRequestFilter;
import timdev.timdev.entity.RQTruck;
import timdev.timdev.entity.RQTruckRequest;
import timdev.timdev.entity.User;
import timdev.timdev.enums.RQRequestStatus;
import timdev.timdev.enums.RQRequestType;
import timdev.timdev.repository.RQTruckRepository;
import timdev.timdev.repository.RQTruckRequestRepository;

@Service
@AllArgsConstructor
public class RQTruckService {

    private final RQTruckRepository rqTruckRepository;
    private final RQTruckRequestRepository rqTruckRequestRepository;

    public List<RQTruck> findActiveTrucks() {
        return rqTruckRepository.findAllByActiveTrueOrderByTruckNumberAsc();
    }

    public List<RQTruck> findActiveTrucksNewestFirst() {
        return rqTruckRepository.findAllByActiveTrueOrderByIdDesc();
    }

    public List<RQTruck> findAllTrucks() {
        return rqTruckRepository.findAllByOrderByTruckNumberAsc();
    }

    public List<RQTruck> findAllTrucksNewestFirst() {
        return rqTruckRepository.findAllByOrderByIdDesc();
    }

    public Optional<RQTruck> findTruckById(Long id) {
        return rqTruckRepository.findById(id);
    }

    public RQTruck createTruck(RQTruck truck) {
        normalizeTruck(truck);
        if (rqTruckRepository.existsByTruckNumber(truck.getTruckNumber())) {
            throw new IllegalArgumentException("Truck number already exists.");
        }
        return rqTruckRepository.save(truck);
    }

    public RQTruck updateTruck(Long id, RQTruck truckDetails) {
        RQTruck truck = rqTruckRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid RQ truck ID: " + id));

        String truckNumber = truckDetails.getTruckNumber() == null ? "" : truckDetails.getTruckNumber().trim();
        if (truckNumber.isEmpty()) {
            throw new IllegalArgumentException("Truck number is required.");
        }
        if (rqTruckRepository.existsByTruckNumberAndIdNot(truckNumber, id)) {
            throw new IllegalArgumentException("Truck number already exists.");
        }

        truck.setTruckNumber(truckNumber);
        truck.setActive(truckDetails.isActive());
        return rqTruckRepository.save(truck);
    }

    public RQTruck toggleTruckStatus(Long id) {
        RQTruck truck = rqTruckRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid RQ truck ID: " + id));
        truck.setActive(!truck.isActive());
        return rqTruckRepository.save(truck);
    }

    public void deleteTruck(Long id) {
        rqTruckRepository.deleteById(id);
    }

    public List<RQTruckRequest> findRequestsByType(RQRequestType requestType) {
        return rqTruckRequestRepository.findByRequestTypeOrderByCreatedAtDesc(requestType);
    }

    public List<RQTruckRequest> findRequests(RQTruckRequestFilter filter) {
        if (filter == null) {
            filter = new RQTruckRequestFilter();
        }

        List<RQTruckRequest> requests = new ArrayList<>(rqTruckRequestRepository.searchRequests(
                filter.getRequestType(),
                filter.getRqTruckId(),
                filter.getStatus(),
                clean(filter.getPriority()),
                clean(filter.getKeyword()),
                filter.getRequestDateFrom(),
                filter.getRequestDateTo(),
                filter.getExpectedDateFrom(),
                filter.getExpectedDateTo()
        ));

        boolean newestFirst = "DESC".equals(filter.getRequestDateSort());
        Comparator<RQTruckRequest> requestDateComparator = newestFirst
                ? Comparator.comparing(RQTruckRequest::getRequestDate,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                : Comparator.comparing(RQTruckRequest::getRequestDate,
                        Comparator.nullsLast(Comparator.naturalOrder()));
        Comparator<LocalDateTime> createdAtComparator = newestFirst
                ? Comparator.nullsLast(Comparator.reverseOrder())
                : Comparator.nullsLast(Comparator.naturalOrder());
        requests.sort(requestDateComparator.thenComparing(
                RQTruckRequest::getCreatedAt,
                createdAtComparator));
        return requests;
    }

    public Optional<RQTruckRequest> findRequestById(Long id) {
        return rqTruckRequestRepository.findById(id);
    }

    public RQTruckRequest createRequest(RQTruckRequest request, Long rqTruckId, RQRequestType requestType, User createdBy) {
        RQTruck truck = rqTruckRepository.findById(rqTruckId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid RQ truck ID: " + rqTruckId));

        request.setRqTruck(truck);
        request.setRequestType(requestType);
        if (request.getRequestDate() == null) {
            request.setRequestDate(LocalDate.now());
        }
        request.setExpectedDate(null);
        request.setObviouslyReceivedDate(null);
        request.setStatus(RQRequestStatus.PENDING);
        request.setCreatedBy(createdBy);
        return rqTruckRequestRepository.save(request);
    }

    public RQTruckRequest updateRequest(Long id, RQTruckRequest requestDetails, Long rqTruckId) {
        RQTruckRequest request = rqTruckRequestRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));
        RQTruck truck = rqTruckRepository.findById(rqTruckId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid RQ truck ID: " + rqTruckId));

        request.setRqTruck(truck);
        request.setRequestNumber(requestDetails.getRequestNumber());
        request.setRequestTitle(requestDetails.getRequestTitle());
        request.setPriority(requestDetails.getPriority());
        request.setRequestDate(requestDetails.getRequestDate());
        request.setHasDriver(requestDetails.isHasDriver());
        request.setDescription(requestDetails.getDescription());
        return rqTruckRequestRepository.save(request);
    }

    public void deleteRequest(Long id) {
        rqTruckRequestRepository.deleteById(id);
    }

    public RQTruckRequest completeExpectedDate(
            Long id,
            LocalDate expectedDate,
            LocalDate obviouslyReceivedDate,
            User updatedBy) {
        RQTruckRequest request = rqTruckRequestRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));

        if (!request.canUpdateExpectedDate()) {
            throw new IllegalStateException("Expected date can only be updated once while the request is pending.");
        }
        if (expectedDate == null || obviouslyReceivedDate == null) {
            throw new IllegalStateException("ថ្ងៃរំពឹងទុក និង ថ្ងៃទទួលបានជាក់ស្តែង ត្រូវតែបញ្ចូល។");
        }
        if (request.getRequestDate() != null
                && (expectedDate.isBefore(request.getRequestDate())
                || obviouslyReceivedDate.isBefore(request.getRequestDate()))) {
            throw new IllegalStateException(
                    "ថ្ងៃរំពឹងទុក និង ថ្ងៃទទួលបានជាក់ស្តែង មិនអាចមុនថ្ងៃស្នើសុំបានទេ។");
        }

        request.setExpectedDate(expectedDate);
        request.setObviouslyReceivedDate(obviouslyReceivedDate);
        request.setExpectedDateUpdatedBy(updatedBy);
        request.setStatus(RQRequestStatus.COMPLETED);
        request.setCompletedAt(LocalDateTime.now());
        return rqTruckRequestRepository.save(request);
    }

    @Transactional
    public void seedTrucks(List<String> truckNumbers) {
        truckNumbers.stream()
                .map(String::trim)
                .filter(truckNumber -> !truckNumber.isEmpty())
                .distinct()
                .filter(truckNumber -> !rqTruckRepository.existsByTruckNumber(truckNumber))
                .map(RQTruck::new)
                .forEach(rqTruckRepository::save);
    }

    private void normalizeTruck(RQTruck truck) {
        truck.setTruckNumber(truck.getTruckNumber() == null ? "" : truck.getTruckNumber().trim());
        if (truck.getTruckNumber().isEmpty()) {
            throw new IllegalArgumentException("Truck number is required.");
        }
    }

    private String clean(String value) {
        return value == null ? null : value.trim();
    }
}
