package timdev.timdev.dto;

public record PaginationItem(Integer page, boolean ellipsis) {

    public static PaginationItem page(int page) {
        return new PaginationItem(page, false);
    }

    public static PaginationItem ellipsisItem() {
        return new PaginationItem(null, true);
    }
}
