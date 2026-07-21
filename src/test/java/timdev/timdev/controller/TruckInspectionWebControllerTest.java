package timdev.timdev.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TruckInspectionWebControllerTest {

    @Test
    void parsesSupportedPageSizesAndFallsBackSafely() {
        assertEquals(10, TruckInspectionWebController.parsePageSize("10"));
        assertEquals(1000, TruckInspectionWebController.parsePageSize("1000"));
        assertEquals(50, TruckInspectionWebController.parsePageSize("all"));
        assertEquals(50, TruckInspectionWebController.parsePageSize("invalid"));
        assertEquals(50, TruckInspectionWebController.parsePageSize("0"));
        assertEquals(50, TruckInspectionWebController.parsePageSize("1001"));
    }
}
