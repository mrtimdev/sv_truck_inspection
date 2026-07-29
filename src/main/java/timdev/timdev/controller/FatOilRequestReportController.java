package timdev.timdev.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import lombok.AllArgsConstructor;
import timdev.timdev.entity.FatOilServiceRequest;
import timdev.timdev.enums.FatOilRequestStatus;
import timdev.timdev.enums.FatOilRequestType;
import timdev.timdev.service.FatOilMonitoringService;

@Controller
@AllArgsConstructor
@RequestMapping("/admin/trucks/fats-oils/request-report")
public class FatOilRequestReportController {

    private final FatOilMonitoringService monitoringService;

    @GetMapping
    public String index(
            @RequestParam(required = false) String licensePlate,
            @RequestParam(required = false) FatOilRequestType type,
            @RequestParam(required = false) FatOilRequestStatus status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            Model model) {
        List<FatOilServiceRequest> requests =
                monitoringService.getRequestReport(licensePlate, type, status, fromDate, toDate);
        model.addAttribute("requests", requests);
        model.addAttribute("licensePlate", licensePlate == null ? "" : licensePlate.trim());
        model.addAttribute("selectedType", type);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("requestTypes", FatOilRequestType.values());
        model.addAttribute("requestStatuses", FatOilRequestStatus.values());
        model.addAttribute("totalRequests", requests.size());
        model.addAttribute("fatsCount",
                requests.stream().filter(request -> request.getType() == FatOilRequestType.FATS).count());
        model.addAttribute("oilsCount",
                requests.stream().filter(request -> request.getType() == FatOilRequestType.OILS).count());
        return "fats_oils_monitoring/report";
    }
}
