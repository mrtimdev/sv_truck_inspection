package timdev.timdev.controller;

import java.time.LocalDate;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import timdev.timdev.service.InspectionDashboardService;

@Controller
public class InspectionDashboardController {

    private final InspectionDashboardService dashboardService;

    public InspectionDashboardController(InspectionDashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/inspections/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("dashboard", dashboardService.getDashboard(LocalDate.now()));
        model.addAttribute("generatedDate", LocalDate.now());
        return "inspections/dashboard";
    }
}
