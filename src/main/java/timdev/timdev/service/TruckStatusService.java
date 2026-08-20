package timdev.timdev.service;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import timdev.timdev.dto.TruckStatusHistoryResponse;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckStatusHistory;
import timdev.timdev.entity.User;
import timdev.timdev.enums.TruckStatus;
import timdev.timdev.repository.TruckRepository;
import timdev.timdev.repository.TruckStatusHistoryRepository;

@Service
public class TruckStatusService {

    private static final DateTimeFormatter HISTORY_DATE_FORMAT =
            DateTimeFormatter.ofPattern("MMM dd, yyyy hh:mm a");

    private final TruckRepository truckRepository;
    private final TruckStatusHistoryRepository historyRepository;

    public TruckStatusService(TruckRepository truckRepository, TruckStatusHistoryRepository historyRepository) {
        this.truckRepository = truckRepository;
        this.historyRepository = historyRepository;
    }

    @Transactional
    public boolean updateStatus(Long truckId, TruckStatus newStatus, User changedBy) {
        Truck truck = truckRepository.findById(truckId)
                .orElseThrow(() -> new IllegalArgumentException("Truck not found"));
        TruckStatus oldStatus = truck.getTruckStatus() == null ? TruckStatus.OPERATE : truck.getTruckStatus();

        if (oldStatus == newStatus) {
            return false;
        }

        truck.setTruckStatus(newStatus);
        truck.setUpdatedBy(changedBy);
        truckRepository.save(truck);

        TruckStatusHistory history = new TruckStatusHistory();
        history.setTruck(truck);
        history.setOldStatus(oldStatus);
        history.setNewStatus(newStatus);
        history.setChangedBy(changedBy);
        historyRepository.save(history);
        return true;
    }

    @Transactional(readOnly = true)
    public List<TruckStatusHistoryResponse> getHistory(Long truckId) {
        Truck truck = truckRepository.findById(truckId)
                .orElseThrow(() -> new IllegalArgumentException("Truck not found"));
        List<TruckStatusHistory> histories = historyRepository.findByTruckIdOrderByChangedAtDesc(truckId);
        List<TruckStatusHistoryResponse> response = new ArrayList<>(histories.size());

        for (int index = 0; index < histories.size(); index++) {
            TruckStatusHistory history = histories.get(index);
            boolean current = index == 0 && history.getNewStatus() == truck.getTruckStatus();
            response.add(new TruckStatusHistoryResponse(
                        history.getId(),
                        history.getOldStatus().getDisplayName(),
                        history.getNewStatus().getDisplayName(),
                        changedByName(history.getChangedBy()),
                        history.getChangedAt() == null ? "—" : history.getChangedAt().format(HISTORY_DATE_FORMAT),
                        current));
        }
        return response;
    }

    private String changedByName(User user) {
        if (user == null) {
            return "System";
        }
        String fullName = user.fullName();
        return fullName == null || fullName.isBlank() || fullName.contains("null")
                ? user.getUsername()
                : fullName;
    }
}
