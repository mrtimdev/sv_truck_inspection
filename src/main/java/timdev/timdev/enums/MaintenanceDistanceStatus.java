package timdev.timdev.enums;

public enum MaintenanceDistanceStatus {
    DUE("ដល់/លើសគីឡូកំណត់"),
    NEAR_DUE("ជិតដល់គីឡូកំណត់"),
    REMAINING("នៅសល់គីឡូ"),
    NO_TARGET("មិនមានគីឡូកំណត់");

    private final String label;

    MaintenanceDistanceStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
