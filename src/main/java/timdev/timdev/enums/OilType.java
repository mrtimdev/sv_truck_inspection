package timdev.timdev.enums;

/**
 * Oil type chosen when recording an oil change.
 * DEFAULT uses the truck's own km interval; other types use a fixed interval.
 */
public enum OilType {
    DEFAULT("Default", null),
    HIPRO("Hipro", 15000.0);

    private final String label;
    private final Double fixedKmForOilsChange;

    OilType(String label, Double fixedKmForOilsChange) {
        this.label = label;
        this.fixedKmForOilsChange = fixedKmForOilsChange;
    }

    public String getLabel() {
        return label;
    }

    public Double getFixedKmForOilsChange() {
        return fixedKmForOilsChange;
    }

    /** Km interval for this oil type, falling back to the truck's own setting. */
    public Double resolveKmForOilsChange(Double truckKmForOilsChange) {
        if (fixedKmForOilsChange != null) {
            return fixedKmForOilsChange;
        }
        return truckKmForOilsChange == null ? 0.0 : truckKmForOilsChange;
    }

    public static OilType orDefault(OilType type) {
        return type == null ? DEFAULT : type;
    }
}
