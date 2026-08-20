package timdev.timdev.enums;

public enum TruckStatus {
    ACCIDENT("Accident"),
    REPAIR("Repair"),
    NO_DRIVER("No Driver"),
    OPERATE("Operate");

    private final String displayName;

    TruckStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
