package timdev.timdev.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.function.Function;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.web.server.ResponseStatusException;

class ReportExportSelectionTest {
    private final List<Long> filteredRows = LongStream.rangeClosed(1, 12).boxed().toList();
    private final Function<Pageable, Page<Long>> fetch = pageable -> {
        assertEquals(ReportExportSelection.SORT, pageable.getSort());
        int start = (int) Math.min(pageable.getOffset(), filteredRows.size());
        int end = (int) Math.min((long) start + pageable.getPageSize(), filteredRows.size());
        return new PageImpl<>(filteredRows.subList(start, end), pageable, filteredRows.size());
    };

    private List<Long> select(String scope, int page, List<Long> ids) {
        return ReportExportSelection.select(scope, page, "5", false, ids, fetch, Function.identity());
    }

    @Test
    void exportsInclusivePageRangesAndPartialLastPage() {
        assertEquals(List.of(6L, 7L, 8L, 9L, 10L), select("current", 1, null));
        assertEquals(filteredRows.subList(0, 10), select("firstToCurrent", 1, null));
        assertEquals(filteredRows.subList(5, 12), select("currentToLast", 1, null));
        assertEquals(filteredRows, select("all", 1, null));
        assertEquals(List.of(11L, 12L), select("current", 2, null));
        assertEquals(filteredRows, select("firstToCurrent", 2, null));
        assertEquals(filteredRows, select("currentToLast", 0, null));
    }

    @Test
    void selectedRowsStayWithinFilteredCurrentPageAndKeepDisplayOrder() {
        assertEquals(List.of(6L, 9L), select("selected", 1, List.of(9L, 6L, 6L, 1L, 99L)));
        assertThrows(ResponseStatusException.class, () -> select("selected", 1, List.of()));
        assertThrows(ResponseStatusException.class, () -> select("selected", 1, List.of(99L)));
    }

    @Test
    void handlesBoundaryRequestsAndShowAll() {
        assertEquals(filteredRows.subList(0, 5), select("current", -1, null));
        assertEquals(List.of(11L, 12L), select("current", 99, null));
        assertEquals(filteredRows, ReportExportSelection.select("current", 1, "all", false,
                null, fetch, Function.identity()));
        assertEquals(List.of(2L, 12L), ReportExportSelection.select("selected", 1, "all", false,
                List.of(12L, 2L), fetch, Function.identity()));
        assertEquals(filteredRows, ReportExportSelection.select(null, 1, "5", true,
                null, fetch, Function.identity()));
        assertThrows(ResponseStatusException.class, () -> select("unknown", 0, null));
        assertThrows(ResponseStatusException.class, () -> ReportExportSelection.select("current", 0, "0", false,
                null, fetch, Function.identity()));
    }

    @Test
    void emptyReportsExportNoRows() {
        assertEquals(List.of(), ReportExportSelection.select("all", 0, "5", false, null,
                pageable -> new PageImpl<Long>(List.of(), pageable, 0), Function.identity()));
    }
}
