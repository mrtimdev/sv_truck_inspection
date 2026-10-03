package timdev.timdev;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.expression.ThymeleafEvaluationContext;
import org.thymeleaf.templateresolver.FileTemplateResolver;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;


import timdev.timdev.dto.CustomUserDetails;
import timdev.timdev.dto.FatOilTruckStatusGroup;
import timdev.timdev.dto.FatOilDistanceStatusRow;
import timdev.timdev.dto.FatOilDistanceStatusRow.MaintenanceSnapshot;
import timdev.timdev.dto.FatOilDistanceStatusSummary;
import timdev.timdev.config.SettingConfig;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.entity.TruckDistance;
import timdev.timdev.entity.User;
import timdev.timdev.enums.OilStatus;
import timdev.timdev.enums.MaintenanceDistanceStatus;
import timdev.timdev.enums.RoleType;

class ReportTemplateRenderTest {

    @Test
    void reportTemplatesParse() {
        FileTemplateResolver resolver = new FileTemplateResolver();
        resolver.setPrefix("src/main/resources/templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML");
        resolver.setCacheable(false);

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        MockServletContext servletContext = new MockServletContext();
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        MockHttpServletResponse response = new MockHttpServletResponse();
        WebContext context = new WebContext(
                JakartaServletWebApplication.buildApplication(servletContext).buildExchange(request, response));
        StaticApplicationContext applicationContext = new StaticApplicationContext();
        applicationContext.getBeanFactory().registerSingleton("setting", new SettingConfig());
        context.setVariable(ThymeleafEvaluationContext.THYMELEAF_EVALUATION_CONTEXT_CONTEXT_VARIABLE_NAME,
                new ThymeleafEvaluationContext(applicationContext, new DefaultConversionService()));
        context.setVariable("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "test-token"));
        context.setVariable("currentUser", new CustomUserDetails(
                new User("template-test", "template@example.com", "password", RoleType.ADMIN)));
        context.setVariable("currentLang", "en");
        context.setVariable("requestURI", "/admin/trucks/fats/reports");
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setLicensePlate("TEST-001");
        truck.setModelName("Test model");
        truck.setGroupName("Test group");
        truck.setYearOfManufacture("2026");

        TruckFatsReport fatsReport = new TruckFatsReport();
        fatsReport.setTruck(truck);
        fatsReport.setDate(LocalDate.now());
        fatsReport.setCurrentKm(10_000.0);
        fatsReport.setCurrentKmForNextChange(10_000.0);
        fatsReport.setEntryKmBalance(-25.0);
        fatsReport.setEntryStatus(OilStatus.OVERDUE);
        fatsReport.setDistanceKm(10_000.0);
        fatsReport.setNextRange(14_000.0);
        fatsReport.setLiterQuantityOfFats(1.0);
        fatsReport.setCreatedAt(LocalDateTime.now());

        TruckOilsReport oilsReport = new TruckOilsReport();
        oilsReport.setTruck(truck);
        oilsReport.setDate(LocalDate.now());
        oilsReport.setCurrentKm(10_000.0);
        oilsReport.setCurrentKmForNextChange(10_000.0);
        oilsReport.setEntryKmBalance(250.0);
        oilsReport.setEntryStatus(OilStatus.PENDING);
        oilsReport.setDistanceKm(10_000.0);
        oilsReport.setNextRange(15_000.0);
        oilsReport.setLiterQuantityOfOils(1.0);
        oilsReport.setCreatedAt(LocalDateTime.now());

        context.setVariable("reports", new PageImpl<>(List.of(fatsReport), PageRequest.of(0, 20), 1));
        context.setVariable("currentPage", 0);
        context.setVariable("totalPages", 0);
        context.setVariable("pageSize", "20");
        context.setVariable("showAll", false);
        context.setVariable("selectedEntryStatus", null);
        context.setVariable("fromDate", null);
        context.setVariable("toDate", null);
        context.setVariable("createdAtStartDate", null);
        context.setVariable("createdAtEndDate", null);
        context.setVariable("trackedEntryStatuses", List.of(OilStatus.OVERDUE, OilStatus.PENDING));
        EnumMap<OilStatus, Long> entryStatusCounts = new EnumMap<>(OilStatus.class);
        entryStatusCounts.put(OilStatus.OVERDUE, 1L);
        entryStatusCounts.put(OilStatus.PENDING, 1L);
        context.setVariable("entryStatusCounts", entryStatusCounts);
        context.setVariable("unknownEntryStatusCount", 0L);
        context.setVariable("trucks", List.of());

        assertDoesNotThrow(() -> engine.process("fats_shoot/reports", context));
        context.setVariable("reports", new PageImpl<>(List.of(oilsReport), PageRequest.of(0, 20), 1));
        assertDoesNotThrow(() -> engine.process("oils_change/reports", context));
        for (String template : List.of("fats_shoot/reports", "oils_change/reports")) {
            context.setVariable("reports", new PageImpl<>(List.of(), PageRequest.of(0, 20), 400));
            context.setVariable("totalPages", 20);
            context.setVariable("fromDate", LocalDate.of(2026, 10, 1));
            context.setVariable("selectedTruckId", 7L);
            for (int page : List.of(0, 9, 19)) {
                context.setVariable("currentPage", page);
                String rendered = engine.process(template, context);
                String pagination = rendered.substring(rendered.indexOf("<nav aria-label=\"Report pagination\""));
                pagination = pagination.substring(0, pagination.indexOf("</nav>"));
                assertTrue(pagination.contains("aria-current=\"page\""), pagination);
                assertTrue(pagination.contains("…"));
                assertTrue(pagination.contains("truck_id=7"));
                assertTrue(pagination.contains("fromDate=Oct%2001,%202026"));
                assertFalse(pagination.contains("page=-1"));
                assertFalse(pagination.contains("page=20&amp;"));
                assertTrue(pagination.contains("aria-disabled=\"true\"" ) == (page == 0 || page == 19));
            }
        }
        context.setVariable("currentPage", 0);
        context.setVariable("totalPages", 0);
        context.setVariable("fromDate", null);
        context.setVariable("entryStatusCounts", null);
        assertDoesNotThrow(() -> engine.process("oils_change/reports", context));

        context.setVariable("truckGroups", new PageImpl<>(
                List.of(new FatOilTruckStatusGroup(truck, null, null)), PageRequest.of(0, 20), 1));
        context.setVariable("statusKeys", List.of("OVERDUE", "PENDING", "SCHEDULED", "NOT_CHANGED", "UNKNOWN"));
        context.setVariable("selectedReportType", "ALL");
        context.setVariable("selectedEntryStatus", "ALL");
        context.setVariable("licensePlate", null);
        context.setVariable("pageNumbers", List.of(0));
        context.setVariable("filterOpen", true);
        assertDoesNotThrow(() -> engine.process("fat_oil/status_report", context));

        MaintenanceSnapshot fatsSnapshot = new MaintenanceSnapshot(
                14_000.0, -250.0, MaintenanceDistanceStatus.DUE,
                LocalDate.now().minusDays(20), false);
        MaintenanceSnapshot oilsSnapshot = new MaintenanceSnapshot(
                15_000.0, 750.0, MaintenanceDistanceStatus.REMAINING,
                LocalDate.now().minusDays(10), true);
        FatOilDistanceStatusRow distanceRow = new FatOilDistanceStatusRow(
                truck, 14_250.0, fatsSnapshot, oilsSnapshot);
        context.setVariable("reportRows", new PageImpl<>(
                List.of(distanceRow), PageRequest.of(0, 20), 1));
        context.setVariable("summary", new FatOilDistanceStatusSummary(List.of(distanceRow)));
        context.setVariable("truckOptions", List.of(truck));
        context.setVariable("selectedTruckId", null);
        context.setVariable("selectedDistanceStatus", "ALL");
        context.setVariable("distanceStatuses", MaintenanceDistanceStatus.values());
        context.setVariable("pageStart", 0);
        assertDoesNotThrow(() -> engine.process("fat_oil/distance_status_report", context));

        TruckDistance truckDistance = new TruckDistance();
        truckDistance.setId(1L);
        truckDistance.setTruck(truck);
        truckDistance.setDate(LocalDate.now());
        truckDistance.setDistance(125.0);
        context.setVariable("distances", List.of(truckDistance));
        context.setVariable("totalDistance", "125.00 km");
        context.setVariable("paginationItems", List.of());
        context.setVariable("fromDateParam", null);
        context.setVariable("toDateParam", null);
        context.setVariable("sortBy", "distanceDate");
        context.setVariable("order", "desc");
        context.setVariable("filterOpen", false);
        assertDoesNotThrow(() -> engine.process("truck-distances/list", context));
    }
}
