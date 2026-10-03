package timdev.timdev.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Selects filtered report rows in the same order as the report screen. */
public final class ReportExportSelection {
    private ReportExportSelection() {}

    public static final Sort SORT = Sort.by("date").descending().and(Sort.by("id").descending());

    public static <T> List<T> select(String scope, int page, String sizeParam, boolean showAll,
            List<Long> selectedIds, Function<Pageable, Page<T>> fetch, Function<T, Long> id) {
        String effectiveScope = scope == null ? (showAll || "all".equalsIgnoreCase(sizeParam) ? "all" : "current") : scope;
        if (!List.of("selected", "current", "firstToCurrent", "currentToLast", "all").contains(effectiveScope)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown export scope");
        }
        if ("selected".equals(effectiveScope) && (selectedIds == null || selectedIds.isEmpty())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one report row");
        }
        boolean allVisible = showAll || "all".equalsIgnoreCase(sizeParam);
        int size;
        try {
            size = allVisible ? Integer.MAX_VALUE : Integer.parseInt(sizeParam);
            if (size <= 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page size");
        }
        int current = allVisible ? 0 : Math.max(0, page);
        Page<T> currentRows = fetch.apply(PageRequest.of(current, size, SORT));
        int last = Math.max(0, currentRows.getTotalPages() - 1);
        if (current > last) {
            current = last;
            currentRows = fetch.apply(PageRequest.of(current, size, SORT));
        }
        if ("selected".equals(effectiveScope)) {
            var ids = new HashSet<>(selectedIds);
            List<T> selected = currentRows.getContent().stream().filter(row -> ids.contains(id.apply(row))).toList();
            if (selected.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected rows are no longer on this filtered page");
            }
            return selected;
        }
        int first = List.of("all", "firstToCurrent").contains(effectiveScope) ? 0 : current;
        int end = List.of("all", "currentToLast").contains(effectiveScope) ? last : current;
        List<T> rows = new ArrayList<>();
        for (int index = first; index <= end; index++) {
            rows.addAll(index == current ? currentRows.getContent()
                    : fetch.apply(PageRequest.of(index, size, SORT)).getContent());
        }
        return rows;
    }
}
