package timdev.timdev.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TruckKmBalanceTest {

    @Test
    void calculatesHistoricalFatsAndOilsBalancesFromDistanceKm() {
        Truck truck = new Truck();
        truck.setKmForFatsShoot(4_000.0);
        truck.setKmForOilsChange(5_000.0);

        assertThat(truck.getKmFatsBalance(10_000.0, 9_500.0)).isEqualTo(-500.0);
        assertThat(truck.getKmOilsBalance(10_000.0, 10_200.0)).isEqualTo(200.0);
    }

    @Test
    void usesInitialTruckTargetsWhenNoPreviousReportExists() {
        Truck truck = new Truck();
        truck.setKmForFatsShoot(4_000.0);
        truck.setKmForOilsChange(5_000.0);

        assertThat(truck.getKmFatsBalance(3_750.0, null)).isEqualTo(250.0);
        assertThat(truck.getKmOilsBalance(5_250.0, null)).isEqualTo(-250.0);
    }
}
