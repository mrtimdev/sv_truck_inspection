package timdev.timdev.enums;

public enum RQRequestType {
    REPAIR("Request Repair"),
    SPARE_PART("Request Spare Part");

    private final String label;

    RQRequestType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
