package timdev.timdev.dto;

public record TruckStatusHistoryResponse(
        Long id,
        String oldStatus,
        String newStatus,
        String changedBy,
        String changedAt,
        boolean current) {
}
