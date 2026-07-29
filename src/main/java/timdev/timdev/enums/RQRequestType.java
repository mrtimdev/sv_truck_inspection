package timdev.timdev.enums;

public enum RQRequestType {
    REPAIR("Repair"),
    SPARE_PART("Spare Part");

    private final String label;

    RQRequestType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
