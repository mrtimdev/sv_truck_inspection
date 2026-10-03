package timdev.timdev.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.DriverManager;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import timdev.timdev.repository.TruckRepository;

class TruckMileageSyncServiceTest {
    @Test
    void syncsBoundedBatchesUsingIdCursor() {
        var repository = mock(TruckRepository.class);
        var service = new TruckMileageSyncService(repository);
        when(repository.findSyncIds(eq(0L), eq(10L), any(Pageable.class))).thenReturn(List.of(2L, 5L));
        var batch = service.syncBatch(0, 10, 2);
        assertThat(batch.nextId()).isEqualTo(5);
        assertThat(batch.processed()).isEqualTo(2);
        assertThat(batch.done()).isFalse();
        verify(repository).syncCurrentKm(List.of(2L, 5L));
        when(repository.findSyncIds(eq(5L), eq(10L), any(Pageable.class))).thenReturn(List.of(9L));
        assertThat(service.syncBatch(5, 10, 2).done()).isTrue();
        assertThatThrownBy(() -> service.syncBatch(0, 10, 101)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    void databaseQueryReplacesMileageWithSumAndZeroForEmptyTrucks() throws Exception {
        String sql = TruckRepository.class.getMethod("syncCurrentKm", List.class).getAnnotation(Query.class).value();
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:mileage;MODE=MySQL", "sa", "");
             var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE trucks (id BIGINT PRIMARY KEY, current_km DOUBLE, updated_at TIMESTAMP)");
            statement.execute("CREATE TABLE truck_distances (truck_id BIGINT, distance DOUBLE)");
            statement.execute("INSERT INTO trucks (id, current_km) VALUES (1,999),(2,999),(3,999)");
            statement.execute("INSERT INTO truck_distances VALUES (1,100),(1,250),(3,50)");
            assertThat(statement.executeUpdate(sql.replace(":ids", "1,2"))).isEqualTo(2);
            try (var result = statement.executeQuery("SELECT current_km FROM trucks ORDER BY id")) {
                result.next(); assertThat(result.getDouble(1)).isEqualTo(350);
                result.next(); assertThat(result.getDouble(1)).isZero();
                result.next(); assertThat(result.getDouble(1)).isEqualTo(999);
            }
            statement.executeUpdate(sql.replace(":ids", "1,2"));
            try (var result = statement.executeQuery("SELECT current_km FROM trucks WHERE id = 1")) {
                result.next(); assertThat(result.getDouble(1)).isEqualTo(350);
            }
        }
    }
}
