package timdev.timdev.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import lombok.AllArgsConstructor;
import timdev.timdev.dto.CustomUserDetails;
import timdev.timdev.entity.FatOilServiceRequest;
import timdev.timdev.enums.FatOilRequestStatus;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.service.FatOilMonitoringService;

@Controller
@AllArgsConstructor
@RequestMapping("/admin/trucks/fats-oils")
public class FatOilRequestReportController {

        private final FatOilMonitoringService monitoringService;

        @GetMapping("/request-pending-and-approve")
        public String index(Model model) {
                configureReportPage(model, "Fats & Oils Pending & Approve",
                                "Fats & Oils Pending & Approve",
                                "Live request review with fast filters, sorting and pagination.",
                                "/admin/trucks/fats-oils/request-pending-and-approve/data",
                                "/admin/trucks/fats-oils/request-pending-and-approve", true);
                return "fats_oils_monitoring/report";
        }

        @GetMapping("/requested")
        public String requested(
                        @RequestParam(required = false) Long openRequest,
                        @RequestParam(required = false) String action,
                        Authentication authentication,
                        Model model) {
                if (openRequest != null && "view".equalsIgnoreCase(action)
                                && hasAuthority(authentication, "FAT_OIL_REQUEST_REPORT")) {
                        return "redirect:/admin/trucks/fats-oils/request-pending-and-approve?openRequest="
                                        + openRequest + "&action=view";
                }
                configureReportPage(model, "Fats & Oils Requested",
                                "Fats & Oils Requested",
                                "Monitor submitted service requests and their latest decision status.",
                                "/admin/trucks/fats-oils/requested/data",
                                "/admin/trucks/fats-oils/requested", false);
                return "fats_oils_monitoring/report";
        }

        private boolean hasAuthority(Authentication authentication, String authority) {
                return authentication != null && authentication.getAuthorities().stream()
                                .map(GrantedAuthority::getAuthority)
                                .anyMatch(authority::equals);
        }

        private void configureReportPage(Model model, String pageTitle, String heading, String subtitle,
                        String dataUrl, String detailsBaseUrl, boolean allowActions) {
                model.addAttribute("requestTypes", FatOilRequestType.values());
                model.addAttribute("requestStatuses", FatOilRequestStatus.values());
                model.addAttribute("pageTitle", pageTitle);
                model.addAttribute("heading", heading);
                model.addAttribute("subtitle", subtitle);
                model.addAttribute("dataUrl", dataUrl);
                model.addAttribute("detailsBaseUrl", detailsBaseUrl);
                model.addAttribute("allowActions", allowActions);
        }

        @GetMapping({ "/request-pending-and-approve/data", "/requested/data" })
        @ResponseBody
        public Map<String, Object> reportData(
                        @RequestParam(required = false) String licensePlate,
                        @RequestParam(required = false) FatOilRequestType type,
                        @RequestParam(required = false) FatOilRequestStatus status,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
                        @RequestParam(defaultValue = "0") int page,
                        @RequestParam(defaultValue = "10") String size,
                        @RequestParam(defaultValue = "createdAt") String sort,
                        @RequestParam(defaultValue = "desc") String direction,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                List<FatOilServiceRequest> statusTotalsBase = monitoringService.getRequestReport(
                                licensePlate, type, null, fromDate, toDate);
                List<FatOilServiceRequest> filtered = new ArrayList<>(statusTotalsBase.stream()
                                .filter(item -> status == null || item.getStatus() == status)
                                .toList());
                Comparator<FatOilServiceRequest> comparator = requestComparator(sort);
                if ("desc".equalsIgnoreCase(direction)) {
                        comparator = comparator.reversed();
                }
                filtered.sort(comparator);

                int totalElements = filtered.size();
                boolean showAll = "all".equalsIgnoreCase(size);
                int requestedSize;
                try {
                        requestedSize = Integer.parseInt(size);
                } catch (NumberFormatException exception) {
                        requestedSize = 10;
                }
                int safeSize = showAll ? Math.max(1, totalElements)
                                : (List.of(10, 25, 50, 100).contains(requestedSize) ? requestedSize : 10);
                int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
                int safePage = Math.max(0, Math.min(page, Math.max(0, totalPages - 1)));
                int start = Math.min(safePage * safeSize, totalElements);
                int end = Math.min(start + safeSize, totalElements);

                Map<String, Object> response = new LinkedHashMap<>();
                Long currentUserId = userDetails == null ? null : userDetails.getUser().getId();
                response.put("rows", filtered.subList(start, end).stream()
                                .map(request -> requestRow(request, currentUserId)).toList());
                response.put("page", safePage);
                response.put("size", safeSize);
                response.put("showAll", showAll);
                response.put("totalElements", totalElements);
                response.put("totalPages", totalPages);
                response.put("from", totalElements == 0 ? 0 : start + 1);
                response.put("to", end);
                response.put("totals", Map.of(
                                "all", statusTotalsBase.size(),
                                "pending", countStatus(statusTotalsBase, FatOilRequestStatus.PENDING),
                                "approved", countStatus(statusTotalsBase, FatOilRequestStatus.APPROVED),
                                "rejected", countStatus(statusTotalsBase, FatOilRequestStatus.REJECTED),
                                "fats", statusTotalsBase.stream().filter(item -> item.getType() == FatOilRequestType.FATS).count(),
                                "oils", statusTotalsBase.stream().filter(item -> item.getType() == FatOilRequestType.OILS).count()));
                return response;
        }

        private long countStatus(List<FatOilServiceRequest> requests, FatOilRequestStatus status) {
                return requests.stream().filter(item -> item.getStatus() == status).count();
        }

        private Comparator<FatOilServiceRequest> requestComparator(String sort) {
                return switch (sort) {
                        case "truck" -> Comparator.comparing(item -> item.getTruck().getLicensePlate().toLowerCase());
                        case "type" -> Comparator.comparing(FatOilServiceRequest::getType);
                        case "status" -> Comparator.comparing(FatOilServiceRequest::getStatus);
                        case "requester" -> Comparator.comparing(item -> item.getRequester().fullName().toLowerCase());
                        case "reason" -> Comparator.comparing(FatOilServiceRequest::getReason,
                                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
                        case "kmForNextDestination" -> Comparator.comparing(FatOilServiceRequest::getKmForNextDestination,
                                        Comparator.nullsLast(Double::compareTo));
                        case "updatedBy" -> Comparator.comparing(
                                        item -> item.getUpdatedBy() == null ? null : item.getUpdatedBy().fullName(),
                                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
                        case "updatedAt" -> Comparator.comparing(FatOilServiceRequest::getUpdatedAt,
                                        Comparator.nullsLast(Comparator.naturalOrder()));
                        case "approvedBy" -> Comparator.comparing(
                                        item -> item.getApprovedBy() == null ? null : item.getApprovedBy().fullName(),
                                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
                        case "approvalComment" -> Comparator.comparing(FatOilServiceRequest::getApprovalComment,
                                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
                        case "rejectedBy" -> Comparator.comparing(
                                        item -> item.getRejectedBy() == null ? null : item.getRejectedBy().fullName(),
                                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
                        case "approvedAt" -> Comparator.comparing(FatOilServiceRequest::getApprovedAt,
                                        Comparator.nullsLast(Comparator.naturalOrder()));
                        case "rejectedAt" -> Comparator.comparing(FatOilServiceRequest::getRejectedAt,
                                        Comparator.nullsLast(Comparator.naturalOrder()));
                        default -> Comparator.comparing(FatOilServiceRequest::getCreatedAt);
                };
        }

        private Map<String, Object> requestRow(FatOilServiceRequest request, Long currentUserId) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", request.getId());
                row.put("truck", request.getTruck().getLicensePlate());
                row.put("type", request.getType().name());
                row.put("typeLabel", request.getType().getLabel());
                row.put("status", request.getStatus().name());
                row.put("reason", request.getReason());
                row.put("kmForNextDestination", request.getKmForNextDestination());
                row.put("requester", request.getRequester().fullName());
                row.put("createdAt", dateValue(request.getCreatedAt()));
                row.put("updatedAt", dateValue(request.getUpdatedAt()));
                row.put("updatedBy", request.getUpdatedBy() == null ? null : request.getUpdatedBy().fullName());
                row.put("editable", request.getStatus() == FatOilRequestStatus.PENDING
                                && currentUserId != null && currentUserId.equals(request.getRequester().getId()));
                row.put("approvedBy", request.getApprovedBy() == null ? null : request.getApprovedBy().fullName());
                row.put("approvedAt", dateValue(request.getApprovedAt()));
                row.put("approvalComment", request.getApprovalComment());
                row.put("rejectedBy", request.getRejectedBy() == null ? null : request.getRejectedBy().fullName());
                row.put("rejectedAt", dateValue(request.getRejectedAt()));
                return row;
        }

        private String dateValue(LocalDateTime value) {
                return value == null ? null : value.toString();
        }

        @GetMapping("/request-pending-and-approve/{id}/action-modal")
        public String getActionModal(
                        @PathVariable Long id,
                        @RequestParam String action,
                        Model model) {
                FatOilServiceRequest request = monitoringService.findRequestById(id)
                                .orElseThrow(() -> new IllegalArgumentException("Request not found."));
                model.addAttribute("request", request);
                model.addAttribute("action", action);
                return "fats_oils_monitoring/request-action-modal :: modal";
        }

        @GetMapping({ "/request-pending-and-approve/{id}/details-modal", "/requested/{id}/details-modal" })
        public String getDetailsModal(@PathVariable Long id, Model model) {
                FatOilServiceRequest request = monitoringService.findRequestById(id)
                                .orElseThrow(() -> new IllegalArgumentException("Request not found."));
                model.addAttribute("request", request);
                return "fats_oils_monitoring/request-details-modal :: modal";
        }

        @GetMapping("/requested/{id}/edit-modal")
        public String getEditModal(@PathVariable Long id,
                        @AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
                FatOilServiceRequest request = monitoringService.findRequestById(id)
                                .orElseThrow(() -> new IllegalArgumentException("Request not found."));
                if (request.getStatus() != FatOilRequestStatus.PENDING
                                || !request.getRequester().getId().equals(userDetails.getUser().getId())) {
                        throw new IllegalStateException("You can only edit your own pending request.");
                }
                model.addAttribute("request", request);
                return "fats_oils_monitoring/request-edit-modal :: modal";
        }

        @PostMapping("/requested/{id}/edit")
        public ResponseEntity<?> editRequest(@PathVariable Long id,
                        @RequestParam String reason,
                        @RequestParam Double kmForNextDestination,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                monitoringService.updateRequest(id, userDetails.getUser(), reason, kmForNextDestination);
                return ResponseEntity.ok(Map.of("success", true, "message", "Request updated successfully."));
        }

        @PostMapping("/requested/{id}/delete")
        public ResponseEntity<?> deleteRequest(@PathVariable Long id,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                monitoringService.deleteRequest(id, userDetails.getUser());
                return ResponseEntity.ok(Map.of("success", true, "message", "Request deleted successfully."));
        }

        @PostMapping("/request-pending-and-approve/{id}/approve")
        public ResponseEntity<?> approveRequest(
                        @PathVariable Long id,
                        @RequestParam(required = false) String comment,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                monitoringService.approveRequest(id, userDetails.getUser(), comment);
                return ResponseEntity.ok(Map.of("success", true, "message", "Request approved successfully."));
        }

        @PostMapping("/request-pending-and-approve/{id}/reject")
        public ResponseEntity<?> rejectRequest(
                        @PathVariable Long id,
                        @RequestParam(required = false) String reason,
                        @AuthenticationPrincipal CustomUserDetails userDetails) {
                monitoringService.rejectRequest(id, userDetails.getUser(), reason);
                return ResponseEntity.ok(Map.of("success", true, "message", "Request rejected successfully."));
        }
}
