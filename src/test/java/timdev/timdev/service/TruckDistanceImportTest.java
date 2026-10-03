package timdev.timdev.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.Optional;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import timdev.timdev.entity.Truck;
import timdev.timdev.repository.TruckDistanceRepository;

class TruckDistanceImportTest {
    private final TruckDistanceRepository repository = mock(TruckDistanceRepository.class, withSettings().mockMaker("mock-maker-subclass"));
    private final TruckService trucks = mock(TruckService.class, withSettings().mockMaker("mock-maker-subclass"));
    private final TruckDistanceService service = new TruckDistanceService(repository, mock(UserService.class, withSettings().mockMaker("mock-maker-subclass")));

    @Test
    void importsTextDatesAndIgnoresEmptyRows() throws Exception {
        Truck truck = truck();
        when(trucks.getByLicensePlate("TR-1")).thenReturn(Optional.of(truck));
        var records = service.importFromExcel(file("03-Oct-26", "TR-1", "1,250 km"), trucks);
        assertThat(records).hasSize(1);
        assertThat(records.get(0).getDate()).isEqualTo(LocalDate.of(2026, 10, 3));
        assertThat(records.get(0).getDistance()).isEqualTo(1250.0);
    }

    @Test
    void rejectsMissingRequiredFieldsBeforeSaving() throws Exception {
        assertThatThrownBy(() -> service.importAndSaveFromExcel(file("", "TR-1", "100"), trucks))
                .hasMessageContaining("Row 2: Date is required");
        assertThatThrownBy(() -> service.importAndSaveFromExcel(file("2026-10-03", "", "100"), trucks))
                .hasMessageContaining("Row 2: Truck is required");
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsInvalidDatesAndNegativeDistances() throws Exception {
        when(trucks.getByLicensePlate("TR-1")).thenReturn(Optional.of(truck()));
        assertThatThrownBy(() -> service.importFromExcel(file("31/02/2026", "TR-1", "100"), trucks))
                .hasMessageContaining("invalid date");
        assertThatThrownBy(() -> service.importFromExcel(file("2026-10-03", "TR-1", "-100"), trucks))
                .hasMessageContaining("greater than 0");
    }

    @Test
    void savesDistancesAndMileageTogether() throws Exception {
        Truck truck = truck();
        when(trucks.getByLicensePlate("TR-1")).thenReturn(Optional.of(truck));
        when(trucks.lockById(1L)).thenReturn(truck);
        var result = service.importAndSaveFromExcel(file("03/10/2026", "TR-1", "100"), trucks);
        assertThat(result.imported()).isEqualTo(1);
        verify(repository).saveAllAndFlush(anyList());
        verify(trucks).syncCurrentKm(java.util.List.of(1L));
    }

    @Test
    void skipsExistingDuplicatesAndStillRepairsMileage() throws Exception {
        Truck truck = truck();
        when(trucks.getByLicensePlate("TR-1")).thenReturn(Optional.of(truck));
        when(trucks.lockById(1L)).thenReturn(truck);
        when(repository.existsByDateAndTruckIdAndDistance(LocalDate.of(2026, 10, 3), 1L, 100.0)).thenReturn(true);
        var result = service.importAndSaveFromExcel(file("2026-10-03", "TR-1", "100"), trucks);
        assertThat(result.imported()).isZero();
        assertThat(result.skipped()).isEqualTo(1);
        verify(repository, never()).saveAllAndFlush(anyList());
        verify(trucks).syncCurrentKm(java.util.List.of(1L));
    }

    @Test
    void skipsDuplicatesWithinTheSameWorkbook() throws Exception {
        Truck truck = truck();
        when(trucks.getByLicensePlate("TR-1")).thenReturn(Optional.of(truck));
        when(trucks.lockById(1L)).thenReturn(truck);
        var result = service.importAndSaveFromExcel(file("2026-10-03", "TR-1", "100", true), trucks);
        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
    }

    private Truck truck() {
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setLicensePlate("TR-1");
        truck.setCurrentKm(500.0);
        return truck;
    }

    private MockMultipartFile file(String date, String plate, String distance) throws Exception {
        return file(date, plate, distance, false);
    }

    private MockMultipartFile file(String date, String plate, String distance, boolean duplicate) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("No.");
            var row = sheet.createRow(1);
            row.createCell(1).setCellValue(date);
            row.createCell(2).setCellValue(plate);
            row.createCell(3).setCellValue(distance);
            sheet.createRow(2).createCell(1).setCellValue("");
            if (duplicate) {
                var repeated = sheet.createRow(3);
                repeated.createCell(1).setCellValue(date);
                repeated.createCell(2).setCellValue(plate);
                repeated.createCell(3).setCellValue(distance);
            }
            workbook.write(output);
            return new MockMultipartFile("file", "distances.xlsx", "application/octet-stream", output.toByteArray());
        }
    }
}
