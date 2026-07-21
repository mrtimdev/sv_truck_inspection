package timdev.timdev.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import lombok.AllArgsConstructor;
import timdev.timdev.dto.FatOilStatusDetailsResponse;
import timdev.timdev.dto.FatOilStatusReportRow;
import timdev.timdev.dto.FatOilTruckStatusGroup;
import timdev.timdev.dto.FatsTruckStatusSummary;
import timdev.timdev.dto.OilChangeTruckStatusSummary;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.OilStatus;
import timdev.timdev.service.TruckFatsReportService;
import timdev.timdev.service.TruckOilsReportService;
import timdev.timdev.service.TruckService;

@AllArgsConstructor
@Controller
@RequestMapping("/admin/trucks/fat-oil/status-report")
public class FatOilStatusReportController {

    private static final List<String> STATUS_KEYS =
            List.of("OVERDUE", "PENDING", "NOT_CHANGED");

    private final TruckService truckService;
    private final TruckFatsReportService fatsReportService;
    private final TruckOilsReportService oilsReportService;

    @GetMapping
    public String index(
            Model model,
            @RequestParam(value = "page", defaultValue = "0") int requestedPage,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "licensePlate", required = false) String licensePlate,
            @RequestParam(value = "reportType", defaultValue = "ALL") String reportTypeParam,
            @RequestParam(value = "entryStatus", defaultValue = "ALL") String entryStatusParam,
            @RequestParam(value = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "createdAtStartDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdAtStartDate,
            @RequestParam(value = "createdAtEndDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdAtEndDate) {

        String reportType = normalizeReportType(reportTypeParam, true);
        String entryStatus = normalizeStatus(entryStatusParam);
        boolean filterOpen = licensePlate != null && !licensePlate.isBlank()
                || !"ALL".equals(reportType)
                || !"ALL".equals(entryStatus)
                || fromDate != null || toDate != null
                || createdAtStartDate != null || createdAtEndDate != null
                || !"20".equalsIgnoreCase(sizeParam);

        Map<Long, FatsTruckStatusSummary> fatsByTruck = new HashMap<>();
        fatsReportService.summarizeByTruckAndEntryStatus(null, fromDate, toDate,
                createdAtStartDate, createdAtEndDate)
                .forEach(summary -> fatsByTruck.put(summary.getTruckId(), summary));

        Map<Long, OilChangeTruckStatusSummary> oilsByTruck = new HashMap<>();
        oilsReportService.summarizeByTruckAndEntryStatus(null, fromDate, toDate,
                createdAtStartDate, createdAtEndDate)
                .forEach(summary -> oilsByTruck.put(summary.getTruckId(), summary));

        List<Truck> filteredTrucks;
        if (licensePlate != null && !licensePlate.isBlank()) {
            filteredTrucks = truckService.findByLicensePlateContaining(licensePlate.trim());
        } else {
            filteredTrucks = truckService.getAll();
        }
        filteredTrucks.sort(Comparator.comparing(Truck::getLicensePlate,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        List<FatOilTruckStatusGroup> allGroups = new ArrayList<>();
        for (Truck truck : filteredTrucks) {
            FatOilTruckStatusGroup group = new FatOilTruckStatusGroup(
                    truck, fatsByTruck.get(truck.getId()), oilsByTruck.get(truck.getId()));
            if (group.hasStatus(reportType, entryStatus)) {
                allGroups.add(group);
            }
        }

        boolean showAll = "all".equalsIgnoreCase(sizeParam);
        int pageSize = showAll ? Math.max(1, allGroups.size()) : parsePageSize(sizeParam, 20);
        int totalPages = allGroups.isEmpty() ? 0 : (int) Math.ceil((double) allGroups.size() / pageSize);
        int currentPage = totalPages == 0 ? 0 : Math.min(Math.max(requestedPage, 0), totalPages - 1);
        int start = Math.min(currentPage * pageSize, allGroups.size());
        int end = Math.min(start + pageSize, allGroups.size());
        List<FatOilTruckStatusGroup> pageGroups = allGroups.subList(start, end);
        Page<FatOilTruckStatusGroup> truckPage = new PageImpl<>(
                pageGroups, PageRequest.of(currentPage, pageSize), allGroups.size());

        model.addAttribute("truckGroups", truckPage);
        model.addAttribute("statusKeys", STATUS_KEYS);
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageNumbers", visiblePageNumbers(currentPage, totalPages));
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("showAll", showAll);
        model.addAttribute("licensePlate", licensePlate);
        model.addAttribute("selectedReportType", reportType);
        model.addAttribute("selectedEntryStatus", entryStatus);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("createdAtStartDate", createdAtStartDate);
        model.addAttribute("createdAtEndDate", createdAtEndDate);
        model.addAttribute("filterOpen", filterOpen);

        return "fat_oil/status_report";
    }

    @GetMapping("/details")
    public ResponseEntity<FatOilStatusDetailsResponse> details(
            @RequestParam("truckId") Long truckId,
            @RequestParam("reportType") String reportTypeParam,
            @RequestParam(value = "entryStatus", defaultValue = "ALL") String entryStatusParam,
            @RequestParam(value = "page", defaultValue = "0") int requestedPage,
            @RequestParam(value = "size", defaultValue = "10") int requestedSize,
            @RequestParam(value = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "createdAtStartDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdAtStartDate,
            @RequestParam(value = "createdAtEndDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdAtEndDate) {

        String reportType = normalizeReportType(reportTypeParam, false);
        if (reportType == null) {
            return ResponseEntity.badRequest().build();
        }
        Truck truck = truckService.findById(truckId).orElse(null);
        if (truck == null) {
            return ResponseEntity.notFound().build();
        }

        String entryStatus = normalizeStatus(entryStatusParam);
        int page = Math.max(0, requestedPage);
        int size = Math.min(100, Math.max(5, requestedSize));
        Sort sort = Sort.by(Sort.Order.desc("date"), Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

        OilStatus status = "ALL".equals(entryStatus) ? null : OilStatus.valueOf(entryStatus);
        Pageable pageable = PageRequest.of(page, size, sort);
        if ("FATS".equals(reportType)) {
            Page<TruckFatsReport> reports = fatsReportService.getAllWithFilteredPageable(pageable, truckId,
                    fromDate, toDate, createdAtStartDate, createdAtEndDate, status);
            return ResponseEntity.ok(new FatOilStatusDetailsResponse(
                    truck.getLicensePlate(), reportType, entryStatus, reports.getNumber(), reports.getSize(),
                    reports.getTotalElements(), reports.getTotalPages(), reports.map(FatOilStatusReportRow::from).getContent()));
        }

        Page<TruckOilsReport> reports = oilsReportService.getAllWithFilteredPageable(pageable, truckId,
                fromDate, toDate, createdAtStartDate, createdAtEndDate, status);
        return ResponseEntity.ok(new FatOilStatusDetailsResponse(
                truck.getLicensePlate(), reportType, entryStatus, reports.getNumber(), reports.getSize(),
                reports.getTotalElements(), reports.getTotalPages(), reports.map(FatOilStatusReportRow::from).getContent()));
    }

    private String normalizeReportType(String value, boolean allowAll) {
        String normalized = value == null ? (allowAll ? "ALL" : null) : value.toUpperCase(Locale.ROOT);
        if ("FATS".equals(normalized) || "OILS".equals(normalized) || (allowAll && "ALL".equals(normalized))) {
            return normalized;
        }
        return allowAll ? "ALL" : null;
    }

    private String normalizeStatus(String value) {
        String normalized = value == null ? "ALL" : value.toUpperCase(Locale.ROOT);
        return "ALL".equals(normalized) || STATUS_KEYS.contains(normalized) ? normalized : "ALL";
    }

    private int parsePageSize(String value, int fallback) {
        try {
            return Math.min(100, Math.max(5, Integer.parseInt(value)));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private List<Integer> visiblePageNumbers(int currentPage, int totalPages) {
        if (totalPages <= 0) return List.of();
        int start = Math.max(0, currentPage - 2);
        int end = Math.min(totalPages - 1, currentPage + 2);
        List<Integer> pages = new ArrayList<>();
        for (int page = start; page <= end; page++) pages.add(page);
        return pages;
    }
}
