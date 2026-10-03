package timdev.timdev.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import timdev.timdev.repository.TruckRepository;

@Service
public class TruckMileageSyncService {
    private final TruckRepository trucks;

    public TruckMileageSyncService(TruckRepository trucks) {
        this.trucks = trucks;
    }

    public record BatchResult(long nextId, int processed, boolean done) {}

    @Transactional
    public BatchResult syncBatch(long afterId, long maxId, int batchSize) {
        if (afterId < 0 || maxId < afterId || batchSize < 1 || batchSize > 100) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid sync cursor or batch size (1–100).");
        }
        var ids = trucks.findSyncIds(afterId, maxId, PageRequest.of(0, batchSize));
        if (!ids.isEmpty()) trucks.syncCurrentKm(ids);
        long nextId = ids.isEmpty() ? afterId : ids.get(ids.size() - 1);
        return new BatchResult(nextId, ids.size(), ids.size() < batchSize || nextId >= maxId);
    }
}
