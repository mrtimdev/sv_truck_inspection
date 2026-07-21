package timdev.timdev.service;

import java.time.LocalDate;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.OilStatus;
import timdev.timdev.dto.OilChangeTruckStatusSummary;
import timdev.timdev.repository.TruckOilsReportRepository;

@AllArgsConstructor
@Service
public class TruckOilsReportService {

    private TruckOilsReportRepository reportRepo;

    public void deleteById(Long id) {
        reportRepo.deleteById(id);
    }

    public TruckOilsReport save(TruckOilsReport report) {
        return reportRepo.save(report);
    }

    public Optional<TruckOilsReport> findById(Long id) {
        return reportRepo.findById(id);
    }

    public List<TruckOilsReport> getAll() {
        return reportRepo.findAll();
    }

    public Page<TruckOilsReport> getAllWithPageable(Pageable pageable) {
        return reportRepo.findAll(pageable);
    }

    public Page<TruckOilsReport> getAllWithPageable(Pageable pageable, Long truckId, LocalDate from, LocalDate to) {
        return reportRepo.findFiltered(truckId, from, to, pageable);
    }

    public Page<TruckOilsReport> getAllWithFilteredPageable(Pageable pageable, Long truckId, LocalDate from,
            LocalDate to, LocalDate createdAtStartDate, LocalDate createdAtEndDate) {
        return getAllWithFilteredPageable(pageable, truckId, from, to, createdAtStartDate, createdAtEndDate, null);
    }

    public Page<TruckOilsReport> getAllWithFilteredPageable(Pageable pageable, Long truckId, LocalDate from,
            LocalDate to, LocalDate createdAtStartDate, LocalDate createdAtEndDate, OilStatus entryStatus) {
        return reportRepo.findAllWithFilters(truckId, from, to, createdAtStartDate, createdAtEndDate, entryStatus,
                pageable);
    }

    public List<Object[]> countByEntryStatus(Long truckId, LocalDate from, LocalDate to,
            LocalDate createdAtStartDate, LocalDate createdAtEndDate) {
        return reportRepo.countByEntryStatusWithFilters(truckId, from, to, createdAtStartDate, createdAtEndDate);
    }

    public List<OilChangeTruckStatusSummary> summarizeByTruckAndEntryStatus(Long truckId, LocalDate from,
            LocalDate to, LocalDate createdAtStartDate, LocalDate createdAtEndDate) {
        Map<Long, OilChangeTruckStatusSummary> summaries = new LinkedHashMap<>();
        for (Object[] row : reportRepo.countByTruckAndEntryStatusWithFilters(
                truckId, from, to, createdAtStartDate, createdAtEndDate)) {
            Long rowTruckId = ((Number) row[0]).longValue();
            OilChangeTruckStatusSummary summary = summaries.computeIfAbsent(rowTruckId,
                    ignored -> new OilChangeTruckStatusSummary(rowTruckId, (String) row[1]));
            summary.add((OilStatus) row[2], ((Number) row[3]).longValue());
        }
        return List.copyOf(summaries.values());
    }

    public List<TruckOilsReport> getAllFiltered(Long truckId, LocalDate from, LocalDate to) {
        return reportRepo.findFiltered(truckId, from, to);
    }

    public List<TruckOilsReport> findTop10ByOrderByDateDesc() {
        return reportRepo.findTop10ByOrderByDateDesc();
    }

    @Transactional
    public void delete(TruckOilsReport report) {
        reportRepo.delete(report);
    }

}
