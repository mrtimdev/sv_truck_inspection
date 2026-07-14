package timdev.timdev.enums;

public enum RQRequestEditPeriodUnit {
    HOURS("Hours"),
    DAYS("Days"),
    WEEKS("Weeks"),
    MONTHS("Months");

    private final String label;

    RQRequestEditPeriodUnit(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
