package timdev.timdev.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckOilsReport;

class OilsStatusReportRowTest {

    @Test
    void currentKmComesDirectlyFromTruck() {
        Truck truck = new Truck();
        truck.setCurrentKm(12_345.67);

        TruckOilsReport historicalReport = new TruckOilsReport();
        historicalReport.setCurrentKm(8_000.0);
        historicalReport.setNextRange(15_000.0);

        OilsStatusReportRow row = new OilsStatusReportRow(truck, historicalReport, 1L);

        assertEquals(12_345.67, row.getCurrentKm());
        assertEquals("12,345.67 km", row.getCurrentKmFormat());
        assertEquals(2_654.33, row.getKmBalance(), 0.001);
    }
}
