package timdev.timdev.controller;

import java.io.IOException;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import timdev.timdev.entity.RQTruck;
import timdev.timdev.service.RQTruckService;

@Controller
@RequestMapping("/requests/module-2/settings/trucks")
@AllArgsConstructor
public class RQTruckSettingsController {

    private final RQTruckService rqTruckService;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("trucks", rqTruckService.findAllTrucksNewestFirst());
        return "requests/module-2/settings/trucks/list";
    }

    @GetMapping("/create")
    public String createForm(Model model) {
        model.addAttribute("truck", new RQTruck());
        return "requests/module-2/settings/trucks/form";
    }

    @PostMapping("/create")
    public String create(@ModelAttribute("truck") RQTruck truck, Model model, RedirectAttributes redirectAttributes) {
        try {
            rqTruckService.createTruck(truck);
            redirectAttributes.addFlashAttribute("success", "Truck created successfully.");
            return "redirect:/requests/module-2/settings/trucks";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            return "requests/module-2/settings/trucks/form";
        }
    }

    @GetMapping("/edit/{id}")
    public String editForm(@PathVariable Long id, Model model) {
        RQTruck truck = rqTruckService.findTruckById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid RQ truck ID: " + id));
        model.addAttribute("truck", truck);
        return "requests/module-2/settings/trucks/form";
    }

    @PostMapping("/edit/{id}")
    public String update(@PathVariable Long id,
                         @ModelAttribute("truck") RQTruck truck,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        try {
            rqTruckService.updateTruck(id, truck);
            redirectAttributes.addFlashAttribute("success", "Truck updated successfully.");
            return "redirect:/requests/module-2/settings/trucks";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            truck.setId(id);
            return "requests/module-2/settings/trucks/form";
        }
    }

    @PostMapping("/import")
    public String importExcel(@RequestParam("file") MultipartFile file,
                              RedirectAttributes redirectAttributes) {
        if (file.isEmpty() || !isExcelFile(file.getOriginalFilename())) {
            redirectAttributes.addFlashAttribute("error", "Please select a valid Excel (.xlsx or .xls) file.");
            return "redirect:/requests/module-2/settings/trucks";
        }

        int imported = 0;
        int skipped = 0;
        DataFormatter formatter = new DataFormatter();

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            int firstDataRow = hasHeader(sheet, formatter) ? sheet.getFirstRowNum() + 1 : sheet.getFirstRowNum();

            for (int rowIndex = firstDataRow; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                String truckNumber = row == null ? "" : formatter.formatCellValue(row.getCell(0)).trim();
                if (truckNumber.isEmpty()) {
                    skipped++;
                    continue;
                }

                RQTruck truck = new RQTruck(truckNumber);
                truck.setHasDriver(parseBooleanValue(formatter.formatCellValue(row.getCell(1)), true));
                truck.setActive(parseBooleanValue(formatter.formatCellValue(row.getCell(2)), true));

                try {
                    rqTruckService.createTruck(truck);
                    imported++;
                } catch (IllegalArgumentException ex) {
                    skipped++;
                }
            }

            redirectAttributes.addFlashAttribute("success",
                    "Excel import completed: " + imported + " imported, " + skipped + " skipped.");
        } catch (IOException | RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", "Unable to import the Excel file: " + ex.getMessage());
        }

        return "redirect:/requests/module-2/settings/trucks";
    }

    @GetMapping("/import-template")
    public void downloadImportTemplate(HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=truck-import-template.xlsx");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Trucks");
            Row header = sheet.createRow(0);
            String[] headers = {"លេខរថយន្ត", "មានតៃកុង/មិនមាន", "Active"};

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);

            for (int column = 0; column < headers.length; column++) {
                header.createCell(column).setCellValue(headers[column]);
                header.getCell(column).setCellStyle(headerStyle);
            }

            Row example = sheet.createRow(1);
            example.createCell(0).setCellValue("4106");
            example.createCell(1).setCellValue("មានតៃកុង");
            example.createCell(2).setCellValue("Active");

            sheet.createFreezePane(0, 1);
            sheet.setColumnWidth(0, 20 * 256);
            sheet.setColumnWidth(1, 26 * 256);
            sheet.setColumnWidth(2, 16 * 256);

            workbook.write(response.getOutputStream());
        }
    }

    @PostMapping("/toggle-status/{id}")
    public String toggleStatus(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        rqTruckService.toggleTruckStatus(id);
        redirectAttributes.addFlashAttribute("success", "Truck status updated.");
        return "redirect:/requests/module-2/settings/trucks";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            rqTruckService.deleteTruck(id);
            redirectAttributes.addFlashAttribute("success", "Truck deleted successfully.");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", "This truck is already used by requests. Deactivate it instead.");
        }
        return "redirect:/requests/module-2/settings/trucks";
    }

    private boolean isExcelFile(String filename) {
        if (filename == null) {
            return false;
        }
        String lowerName = filename.toLowerCase();
        return lowerName.endsWith(".xlsx") || lowerName.endsWith(".xls");
    }

    private boolean hasHeader(Sheet sheet, DataFormatter formatter) {
        Row firstRow = sheet.getRow(sheet.getFirstRowNum());
        if (firstRow == null) {
            return false;
        }
        String firstCell = formatter.formatCellValue(firstRow.getCell(0)).trim().toLowerCase();
        return firstCell.contains("truck") || firstCell.contains("លេខរថយន្ត");
    }

    private boolean parseBooleanValue(String value, boolean defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String normalized = value.trim().toLowerCase();
        return switch (normalized) {
            case "true", "yes", "y", "1", "active", "មាន", "មានតៃកុង" -> true;
            case "false", "no", "n", "0", "inactive", "មិនមាន" -> false;
            default -> defaultValue;
        };
    }
}
