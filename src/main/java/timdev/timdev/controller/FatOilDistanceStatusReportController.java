package timdev.timdev.controller;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import lombok.AllArgsConstructor;
import timdev.timdev.dto.FatOilDistanceStatusRow;
import timdev.timdev.dto.FatOilDistanceStatusSummary;
import timdev.timdev.enums.MaintenanceDistanceStatus;
import timdev.timdev.service.FatOilDistanceStatusReportService;
import timdev.timdev.service.TruckService;

@Controller
@AllArgsConstructor
@RequestMapping("/admin/trucks/fat-oil/distance-status-report")
public class FatOilDistanceStatusReportController {

    private final FatOilDistanceStatusReportService reportService;
    private final TruckService truckService;

    @GetMapping
    public String index(
            Model model,
            @RequestParam(value = "truck_id", required = false) String truckIdParam,
            @RequestParam(value = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate requestedFromDate,
            @RequestParam(value = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate requestedToDate,
            @RequestParam(value = "reportType", defaultValue = "ALL") String reportTypeParam,
            @RequestParam(value = "distanceStatus", defaultValue = "ALL") String statusParam,
            @RequestParam(value = "page", defaultValue = "0") int requestedPage,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam) {

        LocalDate toDate = requestedToDate == null ? LocalDate.now() : requestedToDate;
        LocalDate fromDate = requestedFromDate == null ? toDate.withDayOfMonth(1) : requestedFromDate;
        if (fromDate.isAfter(toDate)) {
            LocalDate swap = fromDate;
            fromDate = toDate;
            toDate = swap;
        }

        Long truckId = parseTruckId(truckIdParam);
        String reportType = normalizeReportType(reportTypeParam);
        MaintenanceDistanceStatus selectedStatus = parseStatus(statusParam);
        FatOilDistanceStatusSummary summary = reportService.build(truckId, fromDate, toDate);

        List<FatOilDistanceStatusRow> filteredRows = summary.getRows().stream()
                .filter(row -> row.matches(reportType, selectedStatus))
                .toList();

        boolean showAll = "all".equalsIgnoreCase(sizeParam);
        int pageSize = showAll ? Math.max(1, filteredRows.size()) : parsePageSize(sizeParam);
        int totalPages = filteredRows.isEmpty() ? 0
                : (int) Math.ceil((double) filteredRows.size() / pageSize);
        int currentPage = totalPages == 0 ? 0 : Math.min(Math.max(0, requestedPage), totalPages - 1);
        int start = Math.min(currentPage * pageSize, filteredRows.size());
        int end = Math.min(start + pageSize, filteredRows.size());
        Page<FatOilDistanceStatusRow> reportPage = new PageImpl<>(
                filteredRows.subList(start, end), PageRequest.of(currentPage, pageSize), filteredRows.size());

        model.addAttribute("reportRows", reportPage);
        model.addAttribute("summary", summary);
        model.addAttribute("truckOptions", truckService.getTrucksRequiringFatAndOil());
        model.addAttribute("selectedTruckId", truckId);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("selectedReportType", reportType);
        model.addAttribute("selectedDistanceStatus", selectedStatus == null ? "ALL" : selectedStatus.name());
        model.addAttribute("distanceStatuses", MaintenanceDistanceStatus.values());
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageNumbers", visiblePageNumbers(currentPage, totalPages));
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("pageStart", start);
        return "fat_oil/distance_status_report";
    }

    static Long parseTruckId(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private String normalizeReportType(String value) {
        String normalized = value == null ? "ALL" : value.toUpperCase(Locale.ROOT);
        return List.of("ALL", "FATS", "OILS").contains(normalized) ? normalized : "ALL";
    }

    private MaintenanceDistanceStatus parseStatus(String value) {
        if (value == null || value.isBlank() || "ALL".equalsIgnoreCase(value)) return null;
        try {
            return MaintenanceDistanceStatus.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private int parsePageSize(String value) {
        try {
            return Math.min(100, Math.max(5, Integer.parseInt(value)));
        } catch (NumberFormatException ignored) {
            return 20;
        }
    }

    private List<Integer> visiblePageNumbers(int currentPage, int totalPages) {
        if (totalPages <= 0) return List.of();
        List<Integer> pages = new ArrayList<>();
        for (int page = Math.max(0, currentPage - 2);
                page <= Math.min(totalPages - 1, currentPage + 2); page++) {
            pages.add(page);
        }
        return pages;
    }
}
