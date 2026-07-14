package timdev.timdev.enums;

public enum RQRequestStatus {
    PENDING("Pending"),
    COMPLETED("Completed");

    private final String label;

    RQRequestStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
