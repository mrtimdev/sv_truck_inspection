package timdev.timdev.controller;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import timdev.timdev.dto.OilsStatusReportRow;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.OilStatus;
import timdev.timdev.repository.TruckOilsReportRepository;
import timdev.timdev.service.TruckService;

/**
 * Report page: /admin/trucks/oils-status-report
 *
 * Shows monthly report per truck:
 * - លើសគីឡូ (Overdue: kmBalance < 0)
 * - ដល់គីឡូ / ជិតដល់ (Scheduled/Pending: 0 <= kmBalance <= 500)
 * - មិនទាន់ដល់គីឡូ (Not Reached: kmBalance > 500)
 * - បានធ្វើរួច (Report Added / Completed)
 */
@AllArgsConstructor
@Controller
@RequestMapping("/admin/trucks/oils-status-report")
public class OilsStatusReportController {

    private final TruckService truckService;
    private final TruckOilsReportRepository oilsReportRepo;

    @GetMapping
    public Object index(
            Model model,
            @RequestParam(value = "page", defaultValue = "0") int requestedPage,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "licensePlate", required = false) String licensePlate,
            @RequestParam(value = "statusFilter", defaultValue = "ALL") String statusFilterParam,
            @RequestParam(value = "reportFilter", defaultValue = "ALL") String reportFilterParam,
            @RequestParam(value = "month", required = false) String monthParam,
            @RequestParam(value = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDateParam,
            @RequestParam(value = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDateParam,
            @RequestParam(value = "export", required = false) String exportParam,
            @RequestParam(value = "truckIds", required = false) List<Long> truckIds,
            HttpServletResponse response) throws IOException {

        LocalDate fromDate = fromDateParam;
        LocalDate toDate = toDateParam;

        // Parse month param if provided (format YYYY-MM)
        if (monthParam != null && !monthParam.isBlank()) {
            try {
                YearMonth ym = YearMonth.parse(monthParam.trim());
                fromDate = ym.atDay(1);
                toDate = ym.atEndOfMonth();
            } catch (Exception ignored) {
            }
        }

        // Default snapshot date
        LocalDate snapshotDate = (toDate != null) ? toDate : LocalDate.now();
        String statusFilter = normalizeStatus(statusFilterParam);
        String reportFilter = normalizeReportFilter(reportFilterParam);

        // ── 1. Load all trucks (optionally filtered by licensePlate) ──────────────
        List<Truck> allTrucks;
        if (licensePlate != null && !licensePlate.isBlank()) {
            allTrucks = truckService.findByLicensePlateContaining(licensePlate.trim());
        } else {
            allTrucks = truckService.getAll();
        }
        allTrucks.sort(Comparator.comparing(Truck::getLicensePlate,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        // ── 2. Batch load: latest oil report per truck as-of snapshotDate ─────────
        List<TruckOilsReport> latestReports = oilsReportRepo.findLatestByTruckAsOf(null, snapshotDate);
        Map<Long, TruckOilsReport> latestByTruck = new HashMap<>();
        for (TruckOilsReport r : latestReports) {
            latestByTruck.put(r.getTruck().getId(), r);
        }

        // ── 3. Batch load: report count per truck within the selected date range ─
        List<Object[]> reportCountRows = oilsReportRepo.countReportsByTruckBetween(fromDate, toDate);
        Map<Long, Long> reportCountByTruck = new HashMap<>();
        for (Object[] row : reportCountRows) {
            Long truckId = ((Number) row[0]).longValue();
            long reportCount = ((Number) row[1]).longValue();
            reportCountByTruck.put(truckId, reportCount);
        }

        // ── 4. Build report rows & counts ─────────────────────────────────────────
        List<OilsStatusReportRow> allRows = new ArrayList<>();
        int overdueCount = 0;
        int pendingCount = 0;
        int scheduledCount = 0;
        int notChangedCount = 0;
        int hasReportCount = 0;
        int noReportCount = 0;

        for (Truck truck : allTrucks) {
            TruckOilsReport lastReport = latestByTruck.get(truck.getId());
            long reportCount = reportCountByTruck.getOrDefault(truck.getId(), 0L);

            // Optional fromDate filter: skip if report is before fromDate
            if (fromDate != null && lastReport != null && lastReport.getDate().isBefore(fromDate)) {
                continue;
            }

            OilsStatusReportRow row = new OilsStatusReportRow(truck, lastReport, reportCount);

            // Count report added status
            if (row.isHasReport()) {
                hasReportCount++;
            } else {
                noReportCount++;
            }

            // Count warning statuses
            switch (row.getStatus()) {
                case OVERDUE    -> overdueCount++;
                case PENDING    -> pendingCount++;
                case SCHEDULED  -> scheduledCount++;
                default         -> notChangedCount++;
            }

            // Apply status filter (including combined SCHEDULED + PENDING for "ដល់គីឡូ / ជិតដល់")
            boolean matchesStatus = switch (statusFilter) {
                case "OVERDUE"           -> row.getStatus() == OilStatus.OVERDUE;
                case "SCHEDULED_PENDING" -> row.getStatus() == OilStatus.SCHEDULED || row.getStatus() == OilStatus.PENDING;
                case "PENDING"           -> row.getStatus() == OilStatus.PENDING;
                case "SCHEDULED"         -> row.getStatus() == OilStatus.SCHEDULED;
                case "NOT_CHANGED"       -> row.getStatus() == OilStatus.NOT_CHANGED;
                default                  -> true;
            };

            // Apply report added filter
            boolean matchesReport = switch (reportFilter) {
                case "HAS_REPORT" -> row.isHasReport();
                case "NO_REPORT"  -> !row.isHasReport();
                default           -> true;
            };

            if (matchesStatus && matchesReport) {
                allRows.add(row);
            }
        }

        // Sort: OVERDUE first (priority), then SCHEDULED, PENDING, NOT_CHANGED
        allRows.sort(Comparator.comparingInt(r -> statusPriority(r.getStatus())));

        // Handle Excel Export if requested
        if ("excel".equalsIgnoreCase(exportParam)) {
            List<OilsStatusReportRow> exportRows = truckIds == null || truckIds.isEmpty()
                    ? allRows
                    : allRows.stream().filter(row -> truckIds.contains(row.getTruck().getId())).toList();
            exportToExcel(exportRows, snapshotDate, response);
            return null;
        }

        // ── 5. Pagination ─────────────────────────────────────────────────────────
        boolean showAll = "all".equalsIgnoreCase(sizeParam);
        int pageSize = showAll ? Math.max(1, allRows.size()) : parsePageSize(sizeParam, 20);
        int totalPages = allRows.isEmpty() ? 0 : (int) Math.ceil((double) allRows.size() / pageSize);
        int currentPage = totalPages == 0 ? 0 : Math.min(Math.max(requestedPage, 0), totalPages - 1);
        int start = Math.min(currentPage * pageSize, allRows.size());
        int end = Math.min(start + pageSize, allRows.size());
        List<OilsStatusReportRow> pageRows = allRows.isEmpty() ? Collections.emptyList()
                : allRows.subList(start, end);

        // ── 6. Model attributes ───────────────────────────────────────────────────
        model.addAttribute("rows", pageRows);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("month", monthParam);
        model.addAttribute("snapshotDate", snapshotDate);
        model.addAttribute("licensePlate", licensePlate);
        model.addAttribute("statusFilter", statusFilter);
        model.addAttribute("reportFilter", reportFilter);
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("showAll", showAll);
        model.addAttribute("size", pageSize);
        model.addAttribute("totalCount", allRows.size());
        model.addAttribute("overdueCount", overdueCount);
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("scheduledCount", scheduledCount);
        model.addAttribute("notChangedCount", notChangedCount);
        model.addAttribute("hasReportCount", hasReportCount);
        model.addAttribute("noReportCount", noReportCount);
        model.addAttribute("filterActive",
                (monthParam != null && !monthParam.isBlank())
                        || fromDate != null
                        || toDate != null
                        || (licensePlate != null && !licensePlate.isBlank())
                        || !"ALL".equals(statusFilter)
                        || !"ALL".equals(reportFilter));

        return "oils_change/oils-status-report";
    }

    @GetMapping("/reports-modal")
    public String reportsModal(
            Model model,
            @RequestParam("truck_id") Long truckId,
            @RequestParam(value = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        Truck truck = truckService.findById(truckId)
                .orElseThrow(() -> new IllegalArgumentException("Truck not found: " + truckId));

        List<TruckOilsReport> reports = new ArrayList<>(oilsReportRepo.findFiltered(truckId, fromDate, toDate));
        reports.sort(Comparator
                .comparing(TruckOilsReport::getDate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(TruckOilsReport::getId, Comparator.nullsLast(Comparator.reverseOrder())));

        model.addAttribute("truck", truck);
        model.addAttribute("reports", reports);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        return "oils_change/oils-status-report-modal";
    }

    // ── Excel Export Helper ───────────────────────────────────────────────────────

    private void exportToExcel(List<OilsStatusReportRow> rows, LocalDate snapshotDate, HttpServletResponse response)
            throws IOException {
        String fileName = "oils-status-report-" + snapshotDate + ".xlsx";
        String encodedFileName = URLEncoder.encode(fileName, StandardCharsets.UTF_8.toString()).replace("+", "%20");

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encodedFileName);
        response.setCharacterEncoding("UTF-8");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Oils Status Report");
            sheet.createFreezePane(0, 2);
            sheet.setAutoFilter(new CellRangeAddress(1, 1, 0, 12));

            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleFont.setColor(IndexedColors.WHITE.getIndex());
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);
            titleStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Row titleRow = sheet.createRow(0);
            titleRow.setHeightInPoints(28);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("របាយការណ៍ស្ថានភាពប្ដូរប្រេង / Oils Status Report — " + snapshotDate);
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 12));

            // Header Style
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(font);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);

            String[] headers = {
                "#", "លេខឡាន (License Plate)", "ប្រភេទ/ម៉ាក (Model)", "ឆ្នាំផលិត (Year)",
                "ផ្នែក (Group)", "របាយការណ៍ (Report Status)", "គីឡូកំណត់ប្ដូរ", "គីឡូបច្ចុប្បន្ន (Current KM)",
                "ថ្ងៃប្ដូរចុងក្រោយ", "គីឡូបានប្ដូរ", "គីឡូត្រូវប្ដូរបន្ទាប់ (Next Range)",
                "គីឡូនៅសល់ (Balance)", "ស្ថានភាព (Warning Level)"
            };

            Row headerRow = sheet.createRow(1);
            headerRow.setHeightInPoints(24);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, i == 0 ? 1800 : 5500);
            }

            CellStyle numberStyle = workbook.createCellStyle();
            numberStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00 \"km\""));
            Map<OilStatus, CellStyle> statusStyles = new HashMap<>();
            statusStyles.put(OilStatus.OVERDUE, statusRowStyle(workbook, IndexedColors.RED, IndexedColors.WHITE));
            statusStyles.put(OilStatus.SCHEDULED, statusRowStyle(workbook, IndexedColors.CORAL, IndexedColors.WHITE));
            statusStyles.put(OilStatus.PENDING, statusRowStyle(workbook, IndexedColors.YELLOW, IndexedColors.BLACK));
            Map<OilStatus, CellStyle> statusNumberStyles = new HashMap<>();
            statusStyles.forEach((status, rowStyle) -> {
                CellStyle statusNumberStyle = workbook.createCellStyle();
                statusNumberStyle.cloneStyleFrom(rowStyle);
                statusNumberStyle.setDataFormat(numberStyle.getDataFormat());
                statusNumberStyles.put(status, statusNumberStyle);
            });

            int rowIdx = 2;
            for (OilsStatusReportRow r : rows) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(rowIdx - 2);
                row.createCell(1).setCellValue(r.getTruck().getLicensePlate());
                row.createCell(2).setCellValue(r.getTruck().getModelName() != null ? r.getTruck().getModelName() : "");
                row.createCell(3).setCellValue(r.getTruck().getYearOfManufacture() != null ? r.getTruck().getYearOfManufacture() : "");
                row.createCell(4).setCellValue(r.getTruck().getGroupName() != null ? r.getTruck().getGroupName() : "");
                row.createCell(5).setCellValue(r.getReportCount());
                row.createCell(6).setCellValue(r.getTruck().getKmForOilsChange());
                row.createCell(7).setCellValue(r.getCurrentKm());

                String lastDateStr = (r.getLastOilsReport() != null && r.getLastOilsReport().getDate() != null)
                        ? r.getLastOilsReport().getDate().toString() : "—";
                row.createCell(8).setCellValue(lastDateStr);

                if (r.getLastOilsReport() == null) {
                    row.createCell(9).setCellValue("—");
                    row.createCell(10).setCellValue("—");
                } else {
                    row.createCell(9).setCellValue(r.getLastOilsReport().getDistanceKm());
                    row.createCell(10).setCellValue(r.getLastOilsReport().getNextRange());
                }
                row.createCell(11).setCellValue(r.getKmBalance());
                row.createCell(12).setCellValue(r.getStatus() != null ? r.getStatus().name() : "NOT_CHANGED");

                for (int column : new int[] {6, 7, 9, 10, 11}) {
                    Cell cell = row.getCell(column);
                    if (cell != null && cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                        cell.setCellStyle(numberStyle);
                    }
                }
                CellStyle rowStyle = statusStyles.get(r.getStatus());
                if (rowStyle != null) {
                    for (int column = 0; column < headers.length; column++) {
                        Cell cell = row.getCell(column);
                        if (cell == null) cell = row.createCell(column);
                        boolean numericKmColumn = column == 6 || column == 7 || column == 9 || column == 10 || column == 11;
                        cell.setCellStyle(numericKmColumn && cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                                ? statusNumberStyles.get(r.getStatus()) : rowStyle);
                    }
                }
            }

            workbook.write(response.getOutputStream());
        }
    }

    private CellStyle statusRowStyle(Workbook workbook, IndexedColors background, IndexedColors foreground) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(background.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Font font = workbook.createFont();
        font.setColor(foreground.getIndex());
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────────

    private String normalizeStatus(String value) {
        if (value == null) return "ALL";
        String upper = value.toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "OVERDUE", "SCHEDULED_PENDING", "PENDING", "SCHEDULED", "NOT_CHANGED" -> upper;
            default -> "ALL";
        };
    }

    private String normalizeReportFilter(String value) {
        if (value == null) return "ALL";
        String upper = value.toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "HAS_REPORT", "NO_REPORT" -> upper;
            default -> "ALL";
        };
    }

    private int statusPriority(OilStatus status) {
        if (status == null) return 4;
        return switch (status) {
            case OVERDUE    -> 1;
            case SCHEDULED  -> 2;
            case PENDING    -> 3;
            default         -> 4;
        };
    }

    private int parsePageSize(String value, int fallback) {
        try {
            return Math.min(200, Math.max(5, Integer.parseInt(value)));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
