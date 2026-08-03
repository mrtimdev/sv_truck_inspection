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
import timdev.timdev.dto.FatsStatusReportRow;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.enums.OilStatus;
import timdev.timdev.repository.TruckFatsReportRepository;
import timdev.timdev.service.TruckService;

@AllArgsConstructor
@Controller
@RequestMapping("/admin/trucks/fats-status-report")
public class FatsStatusReportController {
    private final TruckService truckService;
    private final TruckFatsReportRepository fatsReportRepo;

    @GetMapping
    public Object index(Model model,
            @RequestParam(value = "page", defaultValue = "0") int requestedPage,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "licensePlate", required = false) String licensePlate,
            @RequestParam(value = "statusFilter", defaultValue = "ALL") String statusFilterParam,
            @RequestParam(value = "reportFilter", defaultValue = "ALL") String reportFilterParam,
            @RequestParam(value = "month", required = false) String monthParam,
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDateParam,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDateParam,
            @RequestParam(value = "export", required = false) String exportParam,
            @RequestParam(value = "truckIds", required = false) List<Long> truckIds,
            HttpServletResponse response) throws IOException {
        LocalDate fromDate = fromDateParam;
        LocalDate toDate = toDateParam;
        if (monthParam != null && !monthParam.isBlank()) {
            try {
                YearMonth month = YearMonth.parse(monthParam.trim());
                fromDate = month.atDay(1);
                toDate = month.atEndOfMonth();
            } catch (Exception ignored) { }
        }

        LocalDate snapshotDate = toDate != null ? toDate : LocalDate.now();
        String statusFilter = normalizeStatus(statusFilterParam);
        String reportFilter = normalizeReportFilter(reportFilterParam);
        List<Truck> trucks = licensePlate != null && !licensePlate.isBlank()
                ? truckService.findByLicensePlateContaining(licensePlate.trim()) : truckService.getAll();
        trucks.sort(Comparator.comparing(Truck::getLicensePlate,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        Map<Long, TruckFatsReport> latestByTruck = new HashMap<>();
        fatsReportRepo.findLatestByTruckAsOf(null, snapshotDate)
                .forEach(report -> latestByTruck.put(report.getTruck().getId(), report));
        Map<Long, Long> countsByTruck = new HashMap<>();
        for (Object[] count : fatsReportRepo.countReportsByTruckBetween(fromDate, toDate)) {
            countsByTruck.put(((Number) count[0]).longValue(), ((Number) count[1]).longValue());
        }

        List<FatsStatusReportRow> rows = new ArrayList<>();
        int overdueCount = 0, pendingCount = 0, scheduledCount = 0, notChangedCount = 0;
        int hasReportCount = 0, noReportCount = 0;
        for (Truck truck : trucks) {
            TruckFatsReport latest = latestByTruck.get(truck.getId());
            if (fromDate != null && latest != null && latest.getDate().isBefore(fromDate)) continue;
            FatsStatusReportRow row = new FatsStatusReportRow(
                    truck, latest, countsByTruck.getOrDefault(truck.getId(), 0L));
            if (row.isHasReport()) hasReportCount++; else noReportCount++;
            switch (row.getStatus()) {
                case OVERDUE -> overdueCount++;
                case PENDING -> pendingCount++;
                case SCHEDULED -> scheduledCount++;
                default -> notChangedCount++;
            }
            boolean matchesStatus = switch (statusFilter) {
                case "OVERDUE" -> row.getStatus() == OilStatus.OVERDUE;
                case "SCHEDULED_PENDING" -> row.getStatus() == OilStatus.SCHEDULED || row.getStatus() == OilStatus.PENDING;
                case "PENDING" -> row.getStatus() == OilStatus.PENDING;
                case "SCHEDULED" -> row.getStatus() == OilStatus.SCHEDULED;
                case "NOT_CHANGED" -> row.getStatus() == OilStatus.NOT_CHANGED;
                default -> true;
            };
            boolean matchesReport = switch (reportFilter) {
                case "HAS_REPORT" -> row.isHasReport();
                case "NO_REPORT" -> !row.isHasReport();
                default -> true;
            };
            if (matchesStatus && matchesReport) rows.add(row);
        }
        rows.sort(Comparator.comparingInt(row -> statusPriority(row.getStatus())));
        if ("excel".equalsIgnoreCase(exportParam)) {
            List<FatsStatusReportRow> exportRows = truckIds == null || truckIds.isEmpty()
                    ? rows
                    : rows.stream().filter(row -> truckIds.contains(row.getTruck().getId())).toList();
            exportToExcel(exportRows, snapshotDate, response);
            return null;
        }

        boolean showAll = "all".equalsIgnoreCase(sizeParam);
        int pageSize = showAll ? Math.max(1, rows.size()) : parsePageSize(sizeParam, 20);
        int totalPages = rows.isEmpty() ? 0 : (int) Math.ceil((double) rows.size() / pageSize);
        int currentPage = totalPages == 0 ? 0 : Math.min(Math.max(requestedPage, 0), totalPages - 1);
        int start = Math.min(currentPage * pageSize, rows.size());
        int end = Math.min(start + pageSize, rows.size());
        List<FatsStatusReportRow> pageRows = rows.isEmpty() ? Collections.emptyList() : rows.subList(start, end);

        model.addAttribute("rows", pageRows);
        model.addAttribute("fromDate", fromDate); model.addAttribute("toDate", toDate);
        model.addAttribute("month", monthParam); model.addAttribute("snapshotDate", snapshotDate);
        model.addAttribute("licensePlate", licensePlate); model.addAttribute("statusFilter", statusFilter);
        model.addAttribute("reportFilter", reportFilter); model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", totalPages); model.addAttribute("pageSize", sizeParam);
        model.addAttribute("showAll", showAll); model.addAttribute("size", pageSize);
        model.addAttribute("totalCount", rows.size()); model.addAttribute("overdueCount", overdueCount);
        model.addAttribute("pendingCount", pendingCount); model.addAttribute("scheduledCount", scheduledCount);
        model.addAttribute("notChangedCount", notChangedCount); model.addAttribute("hasReportCount", hasReportCount);
        model.addAttribute("noReportCount", noReportCount);
        model.addAttribute("filterActive",
                (monthParam != null && !monthParam.isBlank())
                        || fromDate != null
                        || toDate != null
                        || (licensePlate != null && !licensePlate.isBlank())
                        || !"ALL".equals(statusFilter)
                        || !"ALL".equals(reportFilter));
        return "fats_shoot/fats-status-report";
    }

    @GetMapping("/reports-modal")
    public String reportsModal(Model model, @RequestParam("truck_id") Long truckId,
            @RequestParam(value = "fromDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        Truck truck = truckService.findById(truckId)
                .orElseThrow(() -> new IllegalArgumentException("Truck not found: " + truckId));
        List<TruckFatsReport> reports = new ArrayList<>(fatsReportRepo.findFiltered(truckId, fromDate, toDate));
        reports.sort(Comparator.comparing(TruckFatsReport::getDate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(TruckFatsReport::getId, Comparator.nullsLast(Comparator.reverseOrder())));
        model.addAttribute("truck", truck); model.addAttribute("reports", reports);
        model.addAttribute("fromDate", fromDate); model.addAttribute("toDate", toDate);
        return "fats_shoot/fats-status-report-modal";
    }

    private void exportToExcel(List<FatsStatusReportRow> rows, LocalDate snapshotDate,
            HttpServletResponse response) throws IOException {
        String fileName = "fats-status-report-" + snapshotDate + ".xlsx";
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" +
                URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20"));
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Fats Status Report");
            sheet.createFreezePane(0, 2);
            sheet.setAutoFilter(new CellRangeAddress(1, 1, 0, 12));

            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true); titleFont.setFontHeightInPoints((short) 16);
            titleFont.setColor(IndexedColors.WHITE.getIndex());
            titleStyle.setFont(titleFont); titleStyle.setAlignment(HorizontalAlignment.CENTER);
            titleStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Row titleRow = sheet.createRow(0); titleRow.setHeightInPoints(28);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("របាយការណ៍ស្ថានភាពបាញ់ខ្លាញ់ / Fats Status Report — " + snapshotDate);
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 12));

            CellStyle style = workbook.createCellStyle();
            Font font = workbook.createFont(); font.setBold(true); font.setColor(IndexedColors.WHITE.getIndex());
            style.setFont(font); style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND); style.setAlignment(HorizontalAlignment.CENTER);
            String[] headers = {"#", "លេខឡាន", "ប្រភេទ/ម៉ាក", "ឆ្នាំផលិត", "ផ្នែក", "របាយការណ៍",
                    "គីឡូកំណត់បាញ់ខ្លាញ់", "គីឡូបច្ចុប្បន្ន", "ថ្ងៃបាញ់ចុងក្រោយ", "គីឡូបានបាញ់",
                    "គីឡូត្រូវបាញ់បន្ទាប់", "គីឡូនៅសល់", "ស្ថានភាព"};
            Row header = sheet.createRow(1); header.setHeightInPoints(24);
            for (int i = 0; i < headers.length; i++) { Cell cell = header.createCell(i); cell.setCellValue(headers[i]); cell.setCellStyle(style); sheet.setColumnWidth(i, i == 0 ? 1800 : 5500); }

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

            int index = 2;
            for (FatsStatusReportRow value : rows) {
                Row row = sheet.createRow(index); row.createCell(0).setCellValue(index - 1); index++;
                Truck truck = value.getTruck(); TruckFatsReport report = value.getLastFatsReport();
                row.createCell(1).setCellValue(truck.getLicensePlate()); row.createCell(2).setCellValue(truck.getModelName() == null ? "" : truck.getModelName());
                row.createCell(3).setCellValue(truck.getYearOfManufacture() == null ? "" : truck.getYearOfManufacture()); row.createCell(4).setCellValue(truck.getGroupName() == null ? "" : truck.getGroupName());
                row.createCell(5).setCellValue(value.getReportCount()); row.createCell(6).setCellValue(truck.getKmForFatsShoot()); row.createCell(7).setCellValue(value.getCurrentKm());
                row.createCell(8).setCellValue(report == null ? "—" : report.getDate().toString());
                if (report == null) { row.createCell(9).setCellValue("—"); row.createCell(10).setCellValue("—"); }
                else { row.createCell(9).setCellValue(report.getDistanceKm()); row.createCell(10).setCellValue(report.getNextRange()); }
                row.createCell(11).setCellValue(value.getKmBalance()); row.createCell(12).setCellValue(value.getStatus().name());
                for (int column : new int[] {6, 7, 9, 10, 11}) {
                    Cell cell = row.getCell(column);
                    if (cell != null && cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) cell.setCellStyle(numberStyle);
                }
                CellStyle rowStyle = statusStyles.get(value.getStatus());
                if (rowStyle != null) for (int column = 0; column < headers.length; column++) {
                    Cell cell = row.getCell(column); if (cell == null) cell = row.createCell(column);
                    boolean numericKmColumn = column == 6 || column == 7 || column == 9 || column == 10 || column == 11;
                    cell.setCellStyle(numericKmColumn && cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                            ? statusNumberStyles.get(value.getStatus()) : rowStyle);
                }
            }
            workbook.write(response.getOutputStream());
        }
    }

    private CellStyle statusRowStyle(Workbook workbook, IndexedColors background, IndexedColors foreground) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(background.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Font font = workbook.createFont(); font.setColor(foreground.getIndex()); font.setBold(true);
        style.setFont(font);
        return style;
    }

    private String normalizeStatus(String value) {
        if (value == null) return "ALL";
        String upper = value.toUpperCase(Locale.ROOT);
        return switch (upper) { case "OVERDUE", "SCHEDULED_PENDING", "PENDING", "SCHEDULED", "NOT_CHANGED" -> upper; default -> "ALL"; };
    }
    private String normalizeReportFilter(String value) {
        if (value == null) return "ALL";
        String upper = value.toUpperCase(Locale.ROOT);
        return switch (upper) { case "HAS_REPORT", "NO_REPORT" -> upper; default -> "ALL"; };
    }
    private int statusPriority(OilStatus status) {
        if (status == null) return 4;
        return switch (status) { case OVERDUE -> 1; case SCHEDULED -> 2; case PENDING -> 3; default -> 4; };
    }
    private int parsePageSize(String value, int fallback) {
        try { return Math.min(200, Math.max(5, Integer.parseInt(value))); }
        catch (NumberFormatException ignored) { return fallback; }
    }
}
