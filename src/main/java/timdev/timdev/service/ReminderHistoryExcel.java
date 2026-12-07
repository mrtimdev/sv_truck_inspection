package timdev.timdev.service;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import timdev.timdev.repository.ReminderAttemptRepository;

@Service
@RequiredArgsConstructor
public class ReminderHistoryExcel {
    public static final ZoneId ZONE = ZoneId.of("Asia/Phnom_Penh");
    private final ReminderAttemptRepository attempts;
    private final HrDriverDirectory directory;

    private final ReminderWorkerProfiles telegram;

    private record DriverContact(String name, String phone, String employeeCode, ReminderWorkerProfiles.Profile profile) {
        void write(Row row, int column) {
            row.createCell(column).setCellValue(name);
            row.createCell(column + 1).setCellValue(phone);
            row.createCell(column + 2).setCellValue(employeeCode);
            row.createCell(column + 3).setCellValue(profile == null ? null : profile.name());
            String username = profile == null ? null : profile.username();
            row.createCell(column + 4).setCellValue(username == null || username.isBlank() ? null :
                    username.startsWith("@") ? username : "@" + username);
        }
    }

    private java.util.function.Function<String, DriverContact> currentDrivers(String plateFilter) {
        List<HrDriverDirectory.Entry> entries;
        try {
            entries = directory.all();
        } catch (org.springframework.web.server.ResponseStatusException unavailable) {
            return plate -> new DriverContact("HR directory unavailable", null, null, null);
        }
        var profiles = telegram.byPhone(entries.stream()
                .filter(e -> e.isCurrentFor(e.licensePlate()) && (plateFilter == null || plateFilter.isBlank()
                        || plateFilter.equalsIgnoreCase(e.licensePlate())))
                .map(HrDriverDirectory.Entry::phone).filter(phone -> !phone.isEmpty()).distinct().toList());
        var contacts = new java.util.HashMap<String, DriverContact>();
        return plate -> contacts.computeIfAbsent(plate, key -> {
            var assignment = HrDriverDirectory.match(entries, key);
            var driver = assignment.driver();
            if (driver == null || !driver.isCurrentFor(key)) return new DriverContact(assignment.warning(), null, null, null);
            return new DriverContact(driver.displayName(), driver.phone(), driver.employeeCode(), profiles.get(driver.phone()));
        });
    }

    public record Filters(String plate, String maintenance, String status, String outcome, LocalDate from, LocalDate to) {
        public Instant start() { return from == null ? Instant.EPOCH : from.atStartOfDay(ZONE).toInstant(); }
        public Instant end() {
            return (to == null ? LocalDate.of(9999, 1, 1) : to.plusDays(1)).atStartOfDay(ZONE).toInstant();
        }
    }

    /** Zero-based bounds in display order. Truck pages count distinct plates. */
    public record Range(long start, long end) {
        public Range {
            if (start < 0 || end < start) throw new IllegalArgumentException("Invalid export range");
        }
        boolean contains(long index) { return index >= start && index < end; }
    }

    public record Selection(Range trucks, Range reminders, Set<String> totalRows, Set<String> attemptIds) {
        public Selection {
            if (trucks == null) trucks = new Range(0, Long.MAX_VALUE);
            if (reminders == null) reminders = new Range(0, Long.MAX_VALUE);
        }
    }

    @Transactional(readOnly = true)
    public void write(OutputStream output, Filters f, boolean totals, boolean deliveries, boolean details, Selection selection) throws IOException {
        var drivers = currentDrivers(f.plate());
        var book = new SXSSFWorkbook(200);
        try (book) {
            book.setCompressTempFiles(true);
            var header = book.createCellStyle();
            var font = book.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(font);
            header.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            if (totals) {
                var table = new ExportTable(book, header, "Totals by truck", List.of("Truck", "Current HR driver", "Driver phone", "Employee code", "Telegram name", "Telegram @username", "Maintenance", "Status",
                        "Distinct reminders", "Sent attempts", "Failed attempts", "Warnings"));
                String previousPlate = null;
                long truckIndex = -1;
                for (var r : attempts.totals(f.plate(), f.maintenance(), f.status(), f.outcome(), f.start(), f.end())) {
                    if (!r.getPlate().equals(previousPlate)) {
                        previousPlate = r.getPlate();
                        truckIndex++;
                    }
                    if (truckIndex >= selection.trucks().end()) break;
                    if (!selection.trucks().contains(truckIndex)) continue;
                    if (selection.totalRows() != null && !selection.totalRows().contains(
                            r.getPlate() + "/" + r.getMaintenance() + "/" + r.getStatus())) continue;
                    var row = table.next();
                    row.createCell(0).setCellValue(r.getPlate());
                    drivers.apply(r.getPlate()).write(row, 1);
                    row.createCell(6).setCellValue(maintenance(r.getMaintenance()));
                    row.createCell(7).setCellValue(status(r.getStatus()));
                    row.createCell(8).setCellValue(r.getReminders());
                    row.createCell(9).setCellValue(r.getSent());
                    row.createCell(10).setCellValue(r.getFailed());
                    row.createCell(11).setCellValue(r.getWarnings());
                }
                table.finish();
            }
            if (deliveries) {
                var columns = new ArrayList<>(List.of("Truck", "Time (Phnom Penh)", "Current HR driver", "Driver phone", "Employee code", "Telegram name", "Telegram @username", "Maintenance", "Status", "Delivery", "Read receipt"));
                if (details) columns.add("Message or error");
                var table = new ExportTable(book, header, "Delivery attempts", columns);
                var timestamp = book.createCellStyle();
                timestamp.setDataFormat(book.createDataFormat().getFormat("dd mmm yyyy hh:mm:ss AM/PM"));
                var date = book.createCellStyle();
                date.setDataFormat(book.createDataFormat().getFormat("dd mmm yyyy"));
                try (var records = attempts.exportAttempts(f.plate(), f.maintenance(), f.status(), f.outcome(), f.start(), f.end())) {
                    var range = selection.reminders();
                    records.skip(range.start()).limit(range.end() - range.start())
                            .filter(r -> selection.attemptIds() == null || selection.attemptIds().contains(r.getId().toString()))
                            .forEach(r -> {
                        var row = table.next();
                        row.createCell(0).setCellValue(r.getPlate());
                        var time = row.createCell(1);
                        var local = r.getOccurredAt().atZone(ZONE).toLocalDateTime();
                        boolean dateOnly = r.getDetail().startsWith("Imported delivery receipt.");
                        time.setCellValue(dateOnly ? local.toLocalDate().atStartOfDay() : local);
                        time.setCellStyle(dateOnly ? date : timestamp);
                        drivers.apply(r.getPlate()).write(row, 2);
                        row.createCell(7).setCellValue(maintenance(r.getMaintenance()));
                        row.createCell(8).setCellValue(status(r.getStatus()));
                        row.createCell(9).setCellValue(r.getOutcome());
                        if ("Sent".equals(r.getOutcome())) row.createCell(10).setCellValue(r.receiptLabel());
                        if (details) row.createCell(11).setCellValue(r.getDetail());
                    });
                }
                table.finish();
            }
            book.write(output);
        } finally {
            book.dispose();
        }
    }

    private static String maintenance(String value) {
        return switch (value) { case "Shoot fats" -> "Greasing"; case "Change oils" -> "Engine Oil"; default -> value; };
    }

    private static String status(String value) {
        return switch (value) { case "RED" -> "Overdue"; case "YELLOW" -> "Due soon"; default -> value; };
    }

    private static final class ExportTable {
        private final SXSSFWorkbook book;
        private final CellStyle header;
        private final String name;
        private final List<String> columns;
        private Sheet sheet;
        private int nextRow;
        private int part;

        ExportTable(SXSSFWorkbook book, CellStyle header, String name, List<String> columns) {
            this.book = book;
            this.header = header;
            this.name = name;
            this.columns = columns;
            open();
        }

        private void open() {
            part++;
            sheet = book.createSheet(part == 1 ? name : name + " " + part);
            sheet.createFreezePane(1, 1);
            var row = sheet.createRow(0);
            row.setHeightInPoints(21);
            for (int i = 0; i < columns.size(); i++) {
                String title = columns.get(i);
                var cell = row.createCell(i);
                cell.setCellValue(title);
                cell.setCellStyle(header);
                int width = switch (title) {
                    case "Message or error" -> 65;
                    case "Read receipt", "Current HR driver", "Telegram name" -> 36;
                    case "Time (Phnom Penh)" -> 30;
                    default -> Math.max(16, title.length() + 5);
                };
                sheet.setColumnWidth(i, width * 256);
            }
            nextRow = 1;
        }

        Row next() {
            if (nextRow == SpreadsheetVersion.EXCEL2007.getMaxRows()) {
                finish();
                open();
            }
            return sheet.createRow(nextRow++);
        }

        void finish() { sheet.setAutoFilter(new CellRangeAddress(0, nextRow - 1, 0, columns.size() - 1)); }
    }
}
