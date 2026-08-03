package timdev.timdev.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckFatsReport;

class FatsStatusReportRowTest {
    @Test
    void currentKmAndBalanceUseCurrentTruckValue() {
        Truck truck = new Truck();
        truck.setCurrentKm(12_000.0);
        TruckFatsReport report = new TruckFatsReport();
        report.setCurrentKm(8_000.0);
        report.setNextRange(14_000.0);

        FatsStatusReportRow row = new FatsStatusReportRow(truck, report, 1L);

        assertEquals(12_000.0, row.getCurrentKm());
        assertEquals(2_000.0, row.getKmBalance());
    }
}
