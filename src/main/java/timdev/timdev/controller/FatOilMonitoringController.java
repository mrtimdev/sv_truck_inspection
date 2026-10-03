package timdev.timdev.controller;

import java.util.List;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.AllArgsConstructor;
import timdev.timdev.dto.CustomUserDetails;
import timdev.timdev.dto.FatOilMonitoringRow;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.service.FatOilMonitoringService;

@Controller
@RequestMapping("/admin/trucks/fats-oils/monitoring")
@AllArgsConstructor
public class FatOilMonitoringController {

    private final FatOilMonitoringService monitoringService;

    @GetMapping
    public String index(
            @RequestParam(name = "licensePlate", required = false) String licensePlate,
            @RequestParam(name = "status", defaultValue = "RED") String requestedStatus,
            @RequestParam(name = "sort", defaultValue = "status") String requestedSort,
            @RequestParam(name = "direction", defaultValue = "desc") String requestedDirection,
            @RequestParam(name = "ajax", defaultValue = "false") boolean ajax,
            Model model) {
        String sort = normalizeSort(requestedSort);
        String direction = "asc".equalsIgnoreCase(requestedDirection) ? "asc" : "desc";
        String status = normalizeStatus(requestedStatus);
        model.addAttribute("licensePlate", licensePlate == null ? "" : licensePlate.trim());
        model.addAttribute("sort", sort);
        model.addAttribute("direction", direction);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("dataLoaded", ajax);
        if (ajax) {
            List<FatOilMonitoringRow> allRows = monitoringService.getAlertRows(licensePlate);
            List<FatOilMonitoringRow> rows = allRows.stream()
                    .filter(row -> !row.requested())
                    .filter(row -> "ALL".equals(status)
                            || ("RED".equals(status) && row.isRed())
                            || ("YELLOW".equals(status) && !row.isRed()))
                    .sorted(sortComparator(sort, direction))
                    .toList();
            model.addAttribute("rows", rows);
            model.addAttribute("redCount", allRows.stream().filter(FatOilMonitoringRow::isRed).count());
            model.addAttribute("yellowCount", allRows.stream().filter(row -> !row.isRed()).count());
            model.addAttribute("requestedCount", allRows.stream().filter(FatOilMonitoringRow::requested).count());
            model.addAttribute("recentRequests", monitoringService.getRecentRequests());
            return "fats_oils_monitoring/index :: monitoring-data";
        }
        return "fats_oils_monitoring/index";
    }

    @PostMapping("/requests")
    public Object submitRequests(
            @RequestParam(name = "selections", required = false) List<String> selections,
            @RequestParam(name = "reason", required = false) String reason,
            @RequestParam(name = "kmForNextDestination", required = false) Double kmForNextDestination,
            @RequestHeader(name = "X-Requested-With", required = false) String requestedWith,
            @AuthenticationPrincipal CustomUserDetails userDetails,
            RedirectAttributes redirectAttributes) {
        boolean ajax = "XMLHttpRequest".equalsIgnoreCase(requestedWith);
        if (selections == null || selections.isEmpty()) {
            return response(ajax, false, "Please select at least one truck service.", redirectAttributes);
        }
        if (reason == null || reason.isBlank()) {
            return response(ajax, false, "Reason is required.", redirectAttributes);
        }

        int created = 0;
        int skipped = 0;
        for (String selection : selections) {
            try {
                String[] values = selection.split(":", 2);
                FatOilRequestType type = FatOilRequestType.valueOf(values[0]);
                Long truckId = Long.valueOf(values[1]);
                if (monitoringService.createRequest(truckId, type, userDetails.getUser(), reason,
                        kmForNextDestination)) {
                    created++;
                } else {
                    skipped++;
                }
            } catch (IllegalArgumentException | IllegalStateException | DataIntegrityViolationException ex) {
                skipped++;
            }
        }

        String message = created + " request(s) submitted, " + skipped + " skipped.";
        return response(ajax, created > 0, message, redirectAttributes);
    }

    private Object response(boolean ajax, boolean success, String message, RedirectAttributes redirectAttributes) {
        if (ajax) {
            return ResponseEntity.ok(Map.of("success", success, "message", message));
        }
        redirectAttributes.addFlashAttribute(success ? "success" : "error", message);
        return redirect();
    }

    private String normalizeSort(String sort) {
        return Set.of("truck", "type", "status", "interval", "currentKm",
                "remainingKm", "latestService", "requested").contains(sort)
                        ? sort
                        : "status";
    }

    private String normalizeStatus(String status) {
        String normalized = status == null ? "RED" : status.trim().toUpperCase();
        return Set.of("RED", "YELLOW", "ALL").contains(normalized) ? normalized : "RED";
    }

    private Comparator<FatOilMonitoringRow> sortComparator(String sort, String direction) {
        Comparator<FatOilMonitoringRow> comparator = switch (sort) {
            case "truck" -> Comparator.comparing(
                    row -> row.truck().getLicensePlate(),
                    Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "type" -> Comparator.comparing(FatOilMonitoringRow::type);
            case "status" -> Comparator.comparing(FatOilMonitoringRow::isRed);
            case "interval" -> Comparator.comparing(
                    FatOilMonitoringRow::serviceIntervalKm,
                    Comparator.nullsLast(Double::compareTo));
            case "currentKm" -> Comparator.comparing(
                    row -> row.truck().getCurrentKm(),
                    Comparator.nullsLast(Double::compareTo));
            case "remainingKm" -> Comparator.comparingDouble(FatOilMonitoringRow::remainingKm);
            case "latestService" -> Comparator.comparing(
                    FatOilMonitoringRow::latestServiceDate,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            default -> Comparator.comparing(FatOilMonitoringRow::requested);
        };
        if ("desc".equals(direction)) {
            comparator = comparator.reversed();
        }
        return comparator
                .thenComparingDouble(FatOilMonitoringRow::remainingKm)
                .thenComparing(row -> row.truck().getLicensePlate(),
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                .thenComparing(FatOilMonitoringRow::type);
    }

    private String redirect() {
        return "redirect:/admin/trucks/fats-oils/monitoring";
    }
}
