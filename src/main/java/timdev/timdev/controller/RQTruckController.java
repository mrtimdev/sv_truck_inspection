package timdev.timdev.controller;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import timdev.timdev.dto.CustomUserDetails;
import timdev.timdev.dto.RQTruckRequestFilter;
import timdev.timdev.entity.RQTruckRequest;
import timdev.timdev.entity.User;
import timdev.timdev.enums.RQRequestStatus;
import timdev.timdev.enums.RQRequestType;
import timdev.timdev.service.RQRequestEditPolicy;
import timdev.timdev.service.RQTruckService;

@Controller
@RequestMapping("/requests/module-2")
@AllArgsConstructor
public class RQTruckController {

    private final RQTruckService rqTruckService;
    private final RQRequestEditPolicy requestEditPolicy;

    @GetMapping
    public String index() {
        return "redirect:/requests/module-2/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        List<RQTruckRequest> requests = rqTruckService.findRequests(new RQTruckRequestFilter());
        long total = requests.size();
        long pending = requests.stream()
                .filter(request -> request.getStatus() == RQRequestStatus.PENDING)
                .count();
        long completed = total - pending;
        long repairs = requests.stream()
                .filter(request -> request.getRequestType() == RQRequestType.REPAIR)
                .count();
        long spareParts = total - repairs;
        long urgent = requests.stream()
                .filter(request -> "URGENT".equals(request.getPriority()) || "CRITICAL".equals(request.getPriority()))
                .count();
        double averageDays = requests.stream()
                .map(RQTruckRequest::getTotalDays)
                .filter(days -> days != null)
                .mapToInt(Integer::intValue)
                .average()
                .orElse(0);

        model.addAttribute("totalRequests", total);
        model.addAttribute("pendingRequests", pending);
        model.addAttribute("completedRequests", completed);
        model.addAttribute("repairRequests", repairs);
        model.addAttribute("sparePartRequests", spareParts);
        model.addAttribute("urgentRequests", urgent);
        model.addAttribute("completionRate", total == 0 ? 0 : Math.round(completed * 100.0 / total));
        model.addAttribute("repairRate", total == 0 ? 0 : Math.round(repairs * 100.0 / total));
        model.addAttribute("sparePartRate", total == 0 ? 0 : Math.round(spareParts * 100.0 / total));
        model.addAttribute("averageDays", Math.round(averageDays * 10.0) / 10.0);
        model.addAttribute("recentRequests", requests.stream().limit(6).toList());
        model.addAttribute("pageTitle", "Request Dashboard");
        return "requests/module-2/dashboard";
    }

    @GetMapping("/repair/list")
    public String repairList(@ModelAttribute("filter") RQTruckRequestFilter filter,
                             @AuthenticationPrincipal CustomUserDetails userDetails,
                             Model model) {
        filter.setRequestType(RQRequestType.REPAIR);
        List<RQTruckRequest> requests = rqTruckService.findRequests(filter);
        model.addAttribute("requests", requests);
        addModifiableRequestIds(model, requests, userDetails);
        addListAttributes(model, filter, RQRequestType.REPAIR, "/requests/module-2/repair/list", false);
        return "requests/module-2/list";
    }

    @GetMapping("/spare-part/list")
    public String sparePartList(@ModelAttribute("filter") RQTruckRequestFilter filter,
                                @AuthenticationPrincipal CustomUserDetails userDetails,
                                Model model) {
        filter.setRequestType(RQRequestType.SPARE_PART);
        List<RQTruckRequest> requests = rqTruckService.findRequests(filter);
        model.addAttribute("requests", requests);
        addModifiableRequestIds(model, requests, userDetails);
        addListAttributes(model, filter, RQRequestType.SPARE_PART, "/requests/module-2/spare-part/list", false);
        return "requests/module-2/list";
    }

    @GetMapping("/reports")
    public String reports(@ModelAttribute("filter") RQTruckRequestFilter filter,
                          @RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "10") int pageSize,
                          Model model) {
        pageSize = Math.max(10, Math.min(pageSize, 100));
        List<RQTruckRequest> filteredRequests = rqTruckService.findRequests(filter);
        int totalItems = filteredRequests.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) totalItems / pageSize));
        page = Math.max(0, Math.min(page, totalPages - 1));
        int fromIndex = Math.min(page * pageSize, totalItems);
        int toIndex = Math.min(fromIndex + pageSize, totalItems);

        model.addAttribute("requests", filteredRequests.subList(fromIndex, toIndex));
        model.addAttribute("currentPage", page);
        model.addAttribute("pageSize", pageSize);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("totalItems", totalItems);
        model.addAttribute("pageStartIndex", fromIndex);
        addListAttributes(model, filter, filter.getRequestType(), "/requests/module-2/reports", true);
        model.addAttribute("pageTitle", "Request Reports");
        return "requests/module-2/list";
    }

    @GetMapping("/reports/export")
    public void exportReports(@ModelAttribute("filter") RQTruckRequestFilter filter,
                              HttpServletResponse response) throws IOException {
        List<RQTruckRequest> requests = rqTruckService.findRequests(filter);
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=request-reports.xlsx");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Request Reports");
            String[] headers = {"No.", "Type", "លេខរថយន្ត", "មានតៃកុង/មិនមាន", "Request",
                    "លេខសំណើរ", "Description", "Priority", "Status", "Request Date",
                    "ថ្ងៃរំពឹងទុក", "ថ្ងៃទទួលបានជាក់ស្តែង", "ចំនួនថ្ងៃ", "Created"};
            Row header = sheet.createRow(0);
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd-mm-yyyy"));
            CellStyle dateTimeStyle = workbook.createCellStyle();
            dateTimeStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd-mm-yyyy hh:mm"));

            for (int column = 0; column < headers.length; column++) {
                header.createCell(column).setCellValue(headers[column]);
                header.getCell(column).setCellStyle(headerStyle);
            }

            for (int index = 0; index < requests.size(); index++) {
                RQTruckRequest request = requests.get(index);
                Row row = sheet.createRow(index + 1);
                row.createCell(0).setCellValue(index + 1);
                row.createCell(1).setCellValue(request.getRequestType().getLabel());
                row.createCell(2).setCellValue(request.getTruckNumber());
                row.createCell(3).setCellValue(request.isHasDriver() ? "មានតៃកុង" : "មិនមាន");
                row.createCell(4).setCellValue(valueOrEmpty(request.getRequestTitle()));
                row.createCell(5).setCellValue(valueOrEmpty(request.getRequestNumber()));
                row.createCell(6).setCellValue(valueOrEmpty(request.getDescription()));
                row.createCell(7).setCellValue(valueOrEmpty(request.getPriority()));
                row.createCell(8).setCellValue(request.getStatus().getLabel());
                if (request.getRequestDate() != null) {
                    row.createCell(9).setCellValue(java.sql.Date.valueOf(request.getRequestDate()));
                    row.getCell(9).setCellStyle(dateStyle);
                }
                if (request.getExpectedDate() != null) {
                    row.createCell(10).setCellValue(java.sql.Date.valueOf(request.getExpectedDate()));
                    row.getCell(10).setCellStyle(dateStyle);
                }
                if (request.getObviouslyReceivedDate() != null) {
                    row.createCell(11).setCellValue(java.sql.Date.valueOf(request.getObviouslyReceivedDate()));
                    row.getCell(11).setCellStyle(dateStyle);
                }
                if (request.getTotalDays() != null) {
                    row.createCell(12).setCellValue(request.getTotalDays());
                }
                if (request.getCreatedAt() != null) {
                    row.createCell(13).setCellValue(java.sql.Timestamp.valueOf(request.getCreatedAt()));
                    row.getCell(13).setCellStyle(dateTimeStyle);
                }
            }

            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(0, requests.size()), 0, headers.length - 1));
            for (int column = 0; column < headers.length; column++) {
                sheet.autoSizeColumn(column);
                sheet.setColumnWidth(column, Math.min(sheet.getColumnWidth(column) + 512, 40 * 256));
            }
            workbook.write(response.getOutputStream());
        }
    }

    @GetMapping("/repair/create")
    public String showRepairForm(Model model) {
        addCreateFormAttributes(model, new RQTruckRequest());
        return "requests/module-2/repair-form";
    }

    @PostMapping("/repair/create")
    public String createRepair(@ModelAttribute("rqRequest") RQTruckRequest rqRequest,
                               @RequestParam("rqTruckId") Long rqTruckId,
                               @AuthenticationPrincipal CustomUserDetails userDetails,
                               Model model) {
        if (!isValidRequest(rqRequest, rqTruckId)) {
            model.addAttribute("error", "Please select លេខរថយន្ត, enter a 5-digit លេខសំណើរ, and enter the repair request.");
            addCreateFormAttributes(model, rqRequest);
            return "requests/module-2/repair-form";
        }

        rqTruckService.createRequest(rqRequest, rqTruckId, RQRequestType.REPAIR, userDetails.getUser());
        return "redirect:/requests/module-2/repair/list?success=created";
    }

    @GetMapping("/repair/edit/{id}")
    public String showRepairEditForm(@PathVariable Long id,
                                     @AuthenticationPrincipal CustomUserDetails userDetails,
                                     RedirectAttributes redirectAttributes,
                                     Model model) {
        RQTruckRequest request = rqTruckService.findRequestById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));
        if (!canCreatorModify(request, userDetails.getUser()) || !RQRequestType.REPAIR.equals(request.getRequestType())) {
            redirectAttributes.addFlashAttribute("error", "This repair request is no longer within your allowed edit period.");
            return "redirect:/requests/module-2/repair/list";
        }

        addCreateFormAttributes(model, request);
        return "requests/module-2/repair-form";
    }

    @PostMapping("/repair/edit/{id}")
    public String updateRepair(@PathVariable Long id,
                               @ModelAttribute("rqRequest") RQTruckRequest rqRequest,
                               @RequestParam("rqTruckId") Long rqTruckId,
                               @AuthenticationPrincipal CustomUserDetails userDetails,
                               RedirectAttributes redirectAttributes,
                               Model model) {
        RQTruckRequest existing = rqTruckService.findRequestById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));
        if (!canCreatorModify(existing, userDetails.getUser()) || !RQRequestType.REPAIR.equals(existing.getRequestType())) {
            redirectAttributes.addFlashAttribute("error", "This repair request is no longer within your allowed edit period.");
            return "redirect:/requests/module-2/repair/list";
        }
        if (!isValidRequest(rqRequest, rqTruckId)) {
            model.addAttribute("error", "Please select លេខរថយន្ត, enter a 5-digit លេខសំណើរ, and enter the repair request.");
            rqRequest.setId(id);
            addCreateFormAttributes(model, rqRequest);
            return "requests/module-2/repair-form";
        }

        rqTruckService.updateRequest(id, rqRequest, rqTruckId);
        redirectAttributes.addFlashAttribute("success", "Repair request updated successfully.");
        return "redirect:/requests/module-2/repair/list";
    }

    @PostMapping("/repair/delete/{id}")
    public String deleteRepair(@PathVariable Long id,
                               @AuthenticationPrincipal CustomUserDetails userDetails,
                               RedirectAttributes redirectAttributes) {
        RQTruckRequest request = rqTruckService.findRequestById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));
        if (!canCreatorModify(request, userDetails.getUser()) || !RQRequestType.REPAIR.equals(request.getRequestType())) {
            redirectAttributes.addFlashAttribute("error", "This repair request is no longer within your allowed delete period.");
            return "redirect:/requests/module-2/repair/list";
        }

        rqTruckService.deleteRequest(id);
        redirectAttributes.addFlashAttribute("success", "Repair request deleted successfully.");
        return "redirect:/requests/module-2/repair/list";
    }

    @GetMapping("/spare-part/create")
    public String showSparePartForm(Model model) {
        addCreateFormAttributes(model, new RQTruckRequest());
        return "requests/module-2/spare-part-form";
    }

    @PostMapping("/spare-part/create")
    public String createSparePart(@ModelAttribute("rqRequest") RQTruckRequest rqRequest,
                                  @RequestParam("rqTruckId") Long rqTruckId,
                                  @AuthenticationPrincipal CustomUserDetails userDetails,
                                  Model model) {
        if (!isValidRequest(rqRequest, rqTruckId)) {
            model.addAttribute("error", "Please select លេខរថយន្ត, enter a 5-digit លេខសំណើរ, and enter the spare part request.");
            addCreateFormAttributes(model, rqRequest);
            return "requests/module-2/spare-part-form";
        }

        rqTruckService.createRequest(rqRequest, rqTruckId, RQRequestType.SPARE_PART, userDetails.getUser());
        return "redirect:/requests/module-2/spare-part/list?success=created";
    }

    @GetMapping("/spare-part/edit/{id}")
    public String showSparePartEditForm(@PathVariable Long id,
                                        @AuthenticationPrincipal CustomUserDetails userDetails,
                                        RedirectAttributes redirectAttributes,
                                        Model model) {
        RQTruckRequest request = rqTruckService.findRequestById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));
        if (!canCreatorModify(request, userDetails.getUser()) || !RQRequestType.SPARE_PART.equals(request.getRequestType())) {
            redirectAttributes.addFlashAttribute("error", "This spare part request is no longer within your allowed edit period.");
            return "redirect:/requests/module-2/spare-part/list";
        }

        addCreateFormAttributes(model, request);
        return "requests/module-2/spare-part-form";
    }

    @PostMapping("/spare-part/edit/{id}")
    public String updateSparePart(@PathVariable Long id,
                                  @ModelAttribute("rqRequest") RQTruckRequest rqRequest,
                                  @RequestParam("rqTruckId") Long rqTruckId,
                                  @AuthenticationPrincipal CustomUserDetails userDetails,
                                  RedirectAttributes redirectAttributes,
                                  Model model) {
        RQTruckRequest existing = rqTruckService.findRequestById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));
        if (!canCreatorModify(existing, userDetails.getUser()) || !RQRequestType.SPARE_PART.equals(existing.getRequestType())) {
            redirectAttributes.addFlashAttribute("error", "This spare part request is no longer within your allowed edit period.");
            return "redirect:/requests/module-2/spare-part/list";
        }
        if (!isValidRequest(rqRequest, rqTruckId)) {
            model.addAttribute("error", "Please select លេខរថយន្ត, enter a 5-digit លេខសំណើរ, and enter the spare part request.");
            rqRequest.setId(id);
            addCreateFormAttributes(model, rqRequest);
            return "requests/module-2/spare-part-form";
        }

        rqTruckService.updateRequest(id, rqRequest, rqTruckId);
        redirectAttributes.addFlashAttribute("success", "Spare part request updated successfully.");
        return "redirect:/requests/module-2/spare-part/list";
    }

    @PostMapping("/spare-part/delete/{id}")
    public String deleteSparePart(@PathVariable Long id,
                                  @AuthenticationPrincipal CustomUserDetails userDetails,
                                  RedirectAttributes redirectAttributes) {
        RQTruckRequest request = rqTruckService.findRequestById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));
        if (!canCreatorModify(request, userDetails.getUser()) || !RQRequestType.SPARE_PART.equals(request.getRequestType())) {
            redirectAttributes.addFlashAttribute("error", "This spare part request is no longer within your allowed delete period.");
            return "redirect:/requests/module-2/spare-part/list";
        }

        rqTruckService.deleteRequest(id);
        redirectAttributes.addFlashAttribute("success", "Spare part request deleted successfully.");
        return "redirect:/requests/module-2/spare-part/list";
    }

    private boolean isValidRequest(RQTruckRequest request, Long rqTruckId) {
        return rqTruckId != null
                && request.getRequestNumber() != null
                && request.getRequestNumber().matches("\\d{5}")
                && request.getRequestTitle() != null
                && !request.getRequestTitle().isBlank();
    }

    @GetMapping("/{id}/expected-date")
    public String showExpectedDateForm(@PathVariable Long id,
                                       @AuthenticationPrincipal CustomUserDetails userDetails,
                                       Model model,
                                       RedirectAttributes redirectAttributes) {
        RQTruckRequest request = rqTruckService.findRequestById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));

        if (isCreator(request, userDetails.getUser())) {
            redirectAttributes.addFlashAttribute("error", "Only other users can update ថ្ងៃរំពឹងទុក.");
            return redirectToList(request);
        }

        if (!request.canUpdateExpectedDate()) {
            redirectAttributes.addFlashAttribute("error", "ថ្ងៃរំពឹងទុក can only be updated one time.");
            return redirectToList(request);
        }

        model.addAttribute("rqRequest", request);
        model.addAttribute("activeRequestType", request.getRequestType());
        return "requests/module-2/expected-date-form";
    }

    @PostMapping("/{id}/expected-date")
    public String updateExpectedDate(@PathVariable Long id,
                                     @RequestParam("expectedDate")
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expectedDate,
                                     @RequestParam("obviouslyReceivedDate")
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate obviouslyReceivedDate,
                                     @AuthenticationPrincipal CustomUserDetails userDetails,
                                     RedirectAttributes redirectAttributes) {
        RQTruckRequest request = rqTruckService.findRequestById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid truck request ID: " + id));
        if (isCreator(request, userDetails.getUser())) {
            redirectAttributes.addFlashAttribute("error", "Only other users can update ថ្ងៃរំពឹងទុក.");
            return redirectToList(request);
        }
        try {
            rqTruckService.completeExpectedDate(id, expectedDate, obviouslyReceivedDate, userDetails.getUser());
            redirectAttributes.addFlashAttribute("success", "ថ្ងៃរំពឹងទុក saved. Request completed.");
        } catch (IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }

        return redirectToList(request);
    }

    private void addCreateFormAttributes(Model model, RQTruckRequest rqRequest) {
        model.addAttribute("rqRequest", rqRequest);
        model.addAttribute("rqTrucks", rqRequest.getId() == null
                ? rqTruckService.findActiveTrucksNewestFirst()
                : rqTruckService.findAllTrucksNewestFirst());
    }

    private void addListAttributes(Model model,
                                   RQTruckRequestFilter filter,
                                   RQRequestType requestType,
                                   String listPath,
                                   boolean reportMode) {
        model.addAttribute("filter", filter);
        model.addAttribute("requestType", requestType);
        model.addAttribute("pageTitle", reportMode ? "Request Reports" : requestType.getLabel() + " List");
        model.addAttribute("listPath", listPath);
        model.addAttribute("reportMode", reportMode);
        model.addAttribute("filterOpen", reportMode ? filter.hasFilters() : filter.hasFiltersWithoutRequestType());
        model.addAttribute("rqTrucks", rqTruckService.findAllTrucksNewestFirst());
        model.addAttribute("statuses", RQRequestStatus.values());
        model.addAttribute("requestTypes", RQRequestType.values());
        model.addAttribute("priorities", List.of("LOW", "NORMAL", "HIGH", "URGENT", "CRITICAL"));
        model.addAttribute("pageSizes", List.of(10, 25, 50, 100));
    }

    private boolean canCreatorModify(RQTruckRequest request, User user) {
        return requestEditPolicy.canModify(request, user);
    }

    private void addModifiableRequestIds(Model model,
                                         List<RQTruckRequest> requests,
                                         CustomUserDetails userDetails) {
        User user = userDetails == null ? null : userDetails.getUser();
        Set<Long> modifiableRequestIds = requests.stream()
                .filter(request -> requestEditPolicy.canModify(request, user))
                .map(RQTruckRequest::getId)
                .collect(Collectors.toSet());
        model.addAttribute("modifiableRequestIds", modifiableRequestIds);
    }

    private boolean isCreator(RQTruckRequest request, User user) {
        return request.getCreatedBy() != null
                && user != null
                && request.getCreatedBy().getId() != null
                && request.getCreatedBy().getId().equals(user.getId());
    }

    private String redirectToList(RQTruckRequest request) {
        if (RQRequestType.SPARE_PART.equals(request.getRequestType())) {
            return "redirect:/requests/module-2/spare-part/list";
        }
        return "redirect:/requests/module-2/repair/list";
    }

    private String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
