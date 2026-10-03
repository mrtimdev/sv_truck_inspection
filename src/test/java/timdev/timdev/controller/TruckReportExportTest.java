package timdev.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;

import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;
import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.OilStatus;
import timdev.timdev.service.TruckFatsReportService;
import timdev.timdev.service.TruckOilsReportService;

class TruckReportExportTest {
    @Test
    void bothEndpointsExportOnlyCheckedRowsInExcelAndPdfWithFilters() throws Exception {
        Truck truck = new Truck();
        truck.setLicensePlate("ROW42");
        TruckFatsReport fat = new TruckFatsReport();
        fat.setId(42L);
        fat.setTruck(truck);
        fat.setCurrentKm(100.0);
        fat.setNextRange(200.0);
        TruckOilsReport oil = new TruckOilsReport();
        oil.setId(42L);
        oil.setTruck(truck);
        oil.setCurrentKm(100.0);
        oil.setNextRange(200.0);

        TruckWebController controller = new TruckWebController();
        ReflectionTestUtils.setField(controller, "fatsReportService", new TruckFatsReportService(null, null) {
            @Override
            public Page<TruckFatsReport> getAllWithFilteredPageable(Pageable pageable, Long truckId,
                    LocalDate from, LocalDate to, LocalDate createdFrom, LocalDate createdTo, OilStatus entryStatus) {
                assertFilters(truckId, from, to, createdFrom, createdTo, entryStatus);
                return new PageImpl<>(List.of(fat), pageable, 1);
            }
        });
        ReflectionTestUtils.setField(controller, "oilsReportService", new TruckOilsReportService(null) {
            @Override
            public Page<TruckOilsReport> getAllWithFilteredPageable(Pageable pageable, Long truckId,
                    LocalDate from, LocalDate to, LocalDate createdFrom, LocalDate createdTo, OilStatus entryStatus) {
                assertFilters(truckId, from, to, createdFrom, createdTo, entryStatus);
                return new PageImpl<>(List.of(oil), pageable, 1);
            }
        });
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
        for (String report : List.of("fats", "oils")) {
            for (String format : List.of("excel", "pdf")) {
                var response = mvc.perform(get("/admin/trucks/" + report + "/reports/export")
                        .param(format, "true").param("scope", "selected").param("selectedIds", "42", "999")
                        .param("truck_id", "7").param("fromDate", "Oct 01, 2026").param("toDate", "Oct 03, 2026")
                        .param("createdAtStartDate", "Oct 01, 2026").param("createdAtEndDate", "Oct 03, 2026")
                        .param("entryStatus", "PENDING"))
                        .andExpect(status().isOk()).andReturn().getResponse();
                if (format.equals("excel")) {
                    try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                        assertEquals(1, workbook.getSheetAt(0).getLastRowNum());
                        assertEquals("ROW42", workbook.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
                    }
                } else {
                    PdfReader reader = new PdfReader(response.getContentAsByteArray());
                    try {
                        String text = PdfTextExtractor.getTextFromPage(reader, 1);
                        assertTrue(text.contains("ROW42"), text);
                    } finally {
                        reader.close();
                    }
                }
            }
            mvc.perform(get("/admin/trucks/" + report + "/reports/export")
                    .param("excel", "true").param("scope", "selected"))
                    .andExpect(status().isBadRequest());
        }
    }

    private static void assertFilters(Long truckId, LocalDate from, LocalDate to,
            LocalDate createdFrom, LocalDate createdTo, OilStatus status) {
        assertEquals(7L, truckId);
        assertEquals(LocalDate.of(2026, 10, 1), from);
        assertEquals(LocalDate.of(2026, 10, 3), to);
        assertEquals(from, createdFrom);
        assertEquals(to, createdTo);
        assertEquals(OilStatus.PENDING, status);
    }
}
