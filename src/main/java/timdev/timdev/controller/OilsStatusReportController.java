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
import timdev.timdev.dto.OilsDailyStatusRow;
import timdev.timdev.dto.OilsDailyTruckCell;
import timdev.timdev.dto.OilsTruckStatusRow;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckDistance;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.OilStatus;
import timdev.timdev.repository.TruckOilsReportRepository;
import timdev.timdev.repository.TruckDistanceRepository;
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
    private final TruckDistanceRepository truckDistanceRepo;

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

        // The report is a date-range report. With no filter, show every day in
        // the current month (including future days, with zero values).
        if (fromDate == null && toDate == null) {
            YearMonth currentMonth = YearMonth.now();
            fromDate = currentMonth.atDay(1);
            toDate = currentMonth.atEndOfMonth();
        } else if (fromDate == null) {
            fromDate = toDate.withDayOfMonth(1);
        } else if (toDate == null) {
            toDate = fromDate.withDayOfMonth(fromDate.lengthOfMonth());
        }
        if (fromDate.isAfter(toDate)) {
            LocalDate swap = fromDate;
            fromDate = toDate;
            toDate = swap;
        }

        DailyReportData reportData = buildDailyReport(fromDate, toDate, licensePlate);
        List<OilsDailyStatusRow> dailyRows = reportData.dailyRows();
        long totalDue = dailyRows.stream().mapToLong(OilsDailyStatusRow::dueTruckCount).sum();
        long totalChanged = dailyRows.stream().mapToLong(OilsDailyStatusRow::changedTruckCount).sum();

        if ("excel".equalsIgnoreCase(exportParam)) {
            exportDailyToExcel(dailyRows, fromDate, toDate, response);
            return null;
        }

        model.addAttribute("dailyRows", dailyRows);
        model.addAttribute("truckRows", reportData.truckRows());
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("licensePlate", licensePlate);
        model.addAttribute("totalDue", totalDue);
        model.addAttribute("totalChanged", totalChanged);
        model.addAttribute("filterActive", licensePlate != null && !licensePlate.isBlank()
                || !YearMonth.from(fromDate).equals(YearMonth.now())
                || !fromDate.equals(YearMonth.now().atDay(1))
                || !toDate.equals(YearMonth.now().atEndOfMonth()));
        return "oils_change/oils-status-report";
    }

    private DailyReportData buildDailyReport(LocalDate fromDate, LocalDate toDate, String licensePlate) {
        String plateFilter = licensePlate == null ? "" : licensePlate.trim().toLowerCase(Locale.ROOT);
        List<Truck> trucks = truckService.getAll().stream()
                .filter(t -> plateFilter.isEmpty() || t.getLicensePlate() != null
                        && t.getLicensePlate().toLowerCase(Locale.ROOT).contains(plateFilter))
                .toList();
        Map<Long, Truck> trucksById = new HashMap<>();
        trucks.forEach(t -> trucksById.put(t.getId(), t));

        List<TruckDistance> distances = truckDistanceRepo.findAllThroughDate(toDate).stream()
                .filter(d -> trucksById.containsKey(d.getTruck().getId())).toList();
        List<TruckOilsReport> reports = oilsReportRepo.findCompletedThroughDate(toDate).stream()
                .filter(r -> trucksById.containsKey(r.getTruck().getId())).toList();

        Map<Long, Double> currentKm = new HashMap<>();
        Map<Long, TruckOilsReport> latestReport = new HashMap<>();
        int distanceIndex = 0;
        int reportIndex = 0;
        List<OilsDailyStatusRow> dailyRows = new ArrayList<>();
        Map<Long, List<OilsDailyTruckCell>> cellsByTruck = new HashMap<>();
        trucks.forEach(t -> cellsByTruck.put(t.getId(), new ArrayList<>()));

        for (LocalDate date = fromDate; !date.isAfter(toDate); date = date.plusDays(1)) {
            while (distanceIndex < distances.size()
                    && !distances.get(distanceIndex).getDate().isAfter(date)) {
                TruckDistance distance = distances.get(distanceIndex++);
                currentKm.merge(distance.getTruck().getId(),
                        distance.getDistance() == null ? 0.0 : distance.getDistance(), Double::sum);
            }

            Map<Long, TruckOilsReport> changesToday = new HashMap<>();
            while (reportIndex < reports.size() && !reports.get(reportIndex).getDate().isAfter(date)) {
                TruckOilsReport report = reports.get(reportIndex++);
                latestReport.put(report.getTruck().getId(), report);
                if (report.getDate().equals(date)) changesToday.put(report.getTruck().getId(), report);
            }

            long dueCount = 0;
            for (Truck truck : trucks) {
                TruckOilsReport last = latestReport.get(truck.getId());
                double km = currentKm.getOrDefault(truck.getId(), 0.0);
                double targetKm = last != null && last.getNextRange() != null
                        ? last.getNextRange()
                        : (truck.getKmForOilsChange() == null ? 0.0 : truck.getKmForOilsChange());
                double balance = targetKm - km;
                OilStatus status = OilStatus.entryStatusForBalance(balance);
                boolean dueAtEndOfDay = balance <= 500.0;

                // A change resets nextRange. Preserve the fact that the truck was
                // due when it entered the oil-change process on this same day.
                TruckOilsReport changed = changesToday.get(truck.getId());
                boolean dueWhenChanged = changed != null
                        && (changed.getEntryKmBalance() != null
                            ? changed.getEntryKmBalance() <= 500.0
                            : changed.getEntryStatus() == OilStatus.OVERDUE
                                || changed.getEntryStatus() == OilStatus.SCHEDULED
                                || changed.getEntryStatus() == OilStatus.PENDING);
                if (dueAtEndOfDay || dueWhenChanged) dueCount++;

                cellsByTruck.get(truck.getId()).add(new OilsDailyTruckCell(
                        date, km, targetKm, balance, status, changed != null,
                        changed == null ? null : changed.getId()));
            }
            dailyRows.add(new OilsDailyStatusRow(date, dueCount, changesToday.size()));
        }
        List<OilsTruckStatusRow> truckRows = trucks.stream()
                .map(t -> new OilsTruckStatusRow(t, cellsByTruck.get(t.getId())))
                .sorted(Comparator
                        .comparingInt(this::truckRowPriority)
                        .thenComparing(row -> row.truck().getLicensePlate(),
                                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        return new DailyReportData(dailyRows, truckRows);
    }

    /** Red first, warning colors second, normal/white rows last. */
    private int truckRowPriority(OilsTruckStatusRow row) {
        if (row.cells().stream().anyMatch(cell -> cell.status() == OilStatus.OVERDUE)) {
            return 0;
        }
        if (row.cells().stream().anyMatch(cell -> cell.status() == OilStatus.SCHEDULED)) {
            return 1;
        }
        if (row.cells().stream().anyMatch(cell -> cell.status() == OilStatus.PENDING)) {
            return 2;
        }
        return 3;
    }

    private record DailyReportData(
            List<OilsDailyStatusRow> dailyRows,
            List<OilsTruckStatusRow> truckRows) {
    }

    private void exportDailyToExcel(List<OilsDailyStatusRow> rows, LocalDate fromDate, LocalDate toDate,
            HttpServletResponse response) throws IOException {
        String fileName = "oils-daily-status-" + fromDate + "-to-" + toDate + ".xlsx";
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''"
                + URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20"));
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Daily Oils Status");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Date");
            header.createCell(1).setCellValue("Due for oil change");
            header.createCell(2).setCellValue("Oil changed");
            int index = 1;
            for (OilsDailyStatusRow item : rows) {
                Row row = sheet.createRow(index++);
                row.createCell(0).setCellValue(item.date().toString());
                row.createCell(1).setCellValue(item.dueTruckCount());
                row.createCell(2).setCellValue(item.changedTruckCount());
            }
            sheet.autoSizeColumn(0);
            sheet.autoSizeColumn(1);
            sheet.autoSizeColumn(2);
            workbook.write(response.getOutputStream());
        }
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
