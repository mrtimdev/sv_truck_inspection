package timdev.timdev.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import timdev.timdev.dto.PaginationItem;

class TruckDistancePaginationTest {

    @Test
    void showsEveryPageWhenThePageCountIsSmall() {
        List<PaginationItem> items = TruckDistanceWebController.buildPagination(2, 5);

        assertThat(items).extracting(PaginationItem::page)
                .containsExactly(0, 1, 2, 3, 4);
        assertThat(items).noneMatch(PaginationItem::ellipsis);
    }

    @Test
    void insertsEllipsesAroundTheCurrentPageForLargeResults() {
        List<PaginationItem> items = TruckDistanceWebController.buildPagination(9, 20);

        assertThat(items).extracting(item -> item.ellipsis() ? "..." : String.valueOf(item.page() + 1))
                .containsExactly("1", "...", "9", "10", "11", "...", "20");
    }

    @Test
    void keepsUsefulPagesVisibleAtTheBeginningAndEnd() {
        assertThat(labels(TruckDistanceWebController.buildPagination(0, 20)))
                .containsExactly("1", "2", "3", "4", "5", "...", "20");
        assertThat(labels(TruckDistanceWebController.buildPagination(19, 20)))
                .containsExactly("1", "...", "16", "17", "18", "19", "20");
    }

    @Test
    void parsesClearedTruckAndDateFilterValuesSafely() {
        assertThat(TruckDistanceWebController.parseTruckId("")).isNull();
        assertThat(TruckDistanceWebController.parseTruckId("null")).isNull();
        assertThat(TruckDistanceWebController.parseTruckId(" 12 ")).isEqualTo(12L);
        assertThat(TruckDistanceWebController.parseFilterDate("2026-07-21"))
                .isEqualTo(LocalDate.of(2026, 7, 21));
        assertThat(TruckDistanceWebController.parseFilterDate("Jul 21, 2026"))
                .isEqualTo(LocalDate.of(2026, 7, 21));
        assertThat(TruckDistanceWebController.parseFilterDate("invalid")).isNull();
    }

    private List<String> labels(List<PaginationItem> items) {
        return items.stream()
                .map(item -> item.ellipsis() ? "..." : String.valueOf(item.page() + 1))
                .toList();
    }
}
