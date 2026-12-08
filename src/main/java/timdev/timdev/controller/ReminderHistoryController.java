package timdev.timdev.controller;

import java.time.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.stream.Collectors;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import timdev.timdev.service.HrDriverDirectory;
import timdev.timdev.service.ReminderHistoryExcel;
import org.springframework.web.server.ResponseStatusException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import timdev.timdev.repository.ReminderAttemptRepository;

@Controller
@RequiredArgsConstructor
public class ReminderHistoryController {
    private static final java.util.List<String> PAGE_SIZES = java.util.List.of("10", "25", "50", "100", "all");
    private final ReminderAttemptRepository attempts;
    private final HrDriverDirectory directory;
    private final ReminderHistoryExcel excel;
    private final timdev.timdev.repository.PipelineObservationRepository pipeline;

    public record PipelinePage(java.util.List<timdev.timdev.repository.PipelineObservationRepository.Event> events, boolean more) {}

    @GetMapping("/settings/maintenance-reminders/history/pipeline")
    @ResponseBody
    public PipelinePage pipeline(@RequestParam(defaultValue="") String plate, @RequestParam(defaultValue="0") int page) {
        if (page < 0 || page > Integer.MAX_VALUE / 50 || plate.length() > 255)
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        var events = pipeline.timeline(plate.strip(), PageRequest.of(page, 50));
        return new PipelinePage(events.getContent(), events.hasNext());
    }

    public record DriverCell(String name, String code, String phone, String warning) {}

    private void addDrivers(Model model, Set<String> plates) {
        var drivers = new HashMap<String, DriverCell>();
        if (!plates.isEmpty()) {
            try {
                var entries = directory.all();
                for (String plate : plates) {
                    var assignment = HrDriverDirectory.match(entries, plate);
                    var driver = assignment.driver();
                    boolean current = driver != null && driver.isCurrentFor(plate);
                    if (current) {
                        drivers.put(plate, new DriverCell(driver.displayName(), driver.employeeCode(), driver.phone(), assignment.warning()));
                    } else {
                        drivers.put(plate, new DriverCell(null, null, null, assignment.warning()));
                    }
                }
            } catch (ResponseStatusException unavailable) {
                model.addAttribute("hrUnavailable", true);
            }
        }
        model.addAttribute("hrDrivers", drivers);
    }

    @GetMapping("/settings/maintenance-reminders/history/receipts")
    @ResponseBody
    public java.util.List<Receipt> receipts(@RequestParam java.util.List<java.util.UUID> ids) {
        if (ids.size() > 30) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST);
        return attempts.findAllById(ids).stream()
                .filter(row -> row.getSeenConfirmedAt() != null)
                .map(row -> new Receipt(row.getId(), row.receiptLabel())).toList();
    }

    @GetMapping("/settings/maintenance-reminders/history/attempts/{id}")
    public String detail(@PathVariable java.util.UUID id, Model model) {
        model.addAttribute("r", attempts.findById(id).orElseThrow(() ->
                new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND)));
        return "admin/reminder_history_detail :: detail";
    }

    public record Receipt(java.util.UUID id, String label) {}

    @GetMapping("/settings/maintenance-reminders/history")
    public String page(Model model) {
        model.addAttribute("pageSizes", PAGE_SIZES);
        return "admin/reminder_history";
    }

    @RequestMapping(value="/settings/maintenance-reminders/history/export.xlsx", method={RequestMethod.GET, RequestMethod.POST})
    public void export(@RequestParam(defaultValue="") String plate, @RequestParam(defaultValue="") String maintenance,
                       @RequestParam(defaultValue="") String status, @RequestParam(defaultValue="") String outcome,
                       @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to,
                       @RequestParam(defaultValue="both") String sheets, @RequestParam(defaultValue="false") boolean details,
                       @RequestBody(required=false) ReminderHistoryExcel.Selection selection,
                       jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        if (!Set.of("both", "totals", "attempts").contains(sheets)) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Unknown worksheet selection");
        }
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Content-Disposition", "attachment; filename=\"reminder-history-" + sheets + "-"
                + LocalDate.now(ReminderHistoryExcel.ZONE) + ".xlsx\"");
        excel.write(response.getOutputStream(), new ReminderHistoryExcel.Filters(plate, maintenance, status, outcome, from, to),
                !sheets.equals("attempts"), !sheets.equals("totals"), details,
                selection == null ? new ReminderHistoryExcel.Selection(null, null, null, null) : selection);
    }

    @GetMapping(value="/settings/maintenance-reminders/history", headers="X-Requested-With=XMLHttpRequest")
    public String history(@RequestParam(defaultValue="") String plate, @RequestParam(defaultValue="") String maintenance,
                          @RequestParam(defaultValue="") String status, @RequestParam(defaultValue="") String outcome,
                          @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to,
                          @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="0") int truckPage,
                          @RequestParam(defaultValue="10") String truckPageSize, @RequestParam(defaultValue="10") String reminderPageSize,
                          @RequestParam(defaultValue="false") boolean truckView, Model model) {
        if (truckView && plate.isBlank()) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST);
        var filters = new ReminderHistoryExcel.Filters(plate, maintenance, status, outcome, from, to);
        Instant start = filters.start();
        Instant end = filters.end();
        String reminderSize = PAGE_SIZES.contains(reminderPageSize) ? reminderPageSize : "10";
        var reminderPaging = reminderSize.equals("all") ? org.springframework.data.domain.Pageable.unpaged()
                : PageRequest.of(Math.max(0, page), Integer.parseInt(reminderSize));
        model.addAttribute("reminderPageSize", reminderSize);
        var results = attempts.attempts(plate, maintenance, status, outcome, start, end, reminderPaging);
        model.addAttribute("truckView", truckView);
        model.addAttribute("results", results);
        String selectedSize = PAGE_SIZES.contains(truckPageSize) ? truckPageSize : "10";
        model.addAttribute("truckPageSize", selectedSize);
        model.addAttribute("pageSizes", PAGE_SIZES);
        model.addAttribute("truckPage", 0);
        model.addAttribute("plate", plate);
        model.addAttribute("maintenance", maintenance);
        model.addAttribute("status", status);
        model.addAttribute("outcome", outcome);
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        if (truckView) return "admin/reminder_history_results :: deliveries";
        model.addAttribute("plates", attempts.plates());
        var totals = attempts.totals(plate, maintenance, status, outcome, start, end);
        var displayedPlates = new HashSet<String>();
        var grouped = totals.stream().collect(Collectors.groupingBy(
                ReminderAttemptRepository.Totals::getPlate, LinkedHashMap::new, Collectors.toList()));
        var trucks = new ArrayList<>(grouped.entrySet());
        int pageSize = selectedSize.equals("all") ? Math.max(1, trucks.size()) : Integer.parseInt(selectedSize);
        int lastTruckPage = Math.max(0, (trucks.size() - 1) / pageSize);
        int currentTruckPage = Math.min(Math.max(0, truckPage), lastTruckPage);
        int offset = currentTruckPage * pageSize;
        var groups = new PageImpl<>(trucks.subList(offset, Math.min(offset + pageSize, trucks.size())),
                PageRequest.of(currentTruckPage, pageSize), trucks.size());
        model.addAttribute("groups", groups);
        model.addAttribute("truckPage", currentTruckPage);
        groups.forEach(group -> displayedPlates.add(group.getKey()));
        results.forEach(row -> displayedPlates.add(row.getPlate()));
        addDrivers(model, displayedPlates);
        model.addAttribute("sentCount", totals.stream().mapToLong(ReminderAttemptRepository.Totals::getSent).sum());
        model.addAttribute("warningCount", totals.stream().mapToLong(ReminderAttemptRepository.Totals::getWarnings).sum());
        model.addAttribute("failedCount", totals.stream().mapToLong(ReminderAttemptRepository.Totals::getFailed).sum());

        return "admin/reminder_history_results :: results";
    }
}
