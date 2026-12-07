package timdev.timdev.enums;

public enum MaintenanceColor {
    RED, YELLOW, NORMAL, UNKNOWN;

    public boolean matchesFilter(String filter) {
        return switch (filter) {
            case "RED", "YELLOW", "NORMAL" -> name().equals(filter);
            default -> true;
        };
    }

    public static MaintenanceColor forBalance(Double balance) {
        if (balance == null) return UNKNOWN;
        if (balance < 0) return RED;
        return balance <= 500 ? YELLOW : NORMAL;
    }
}
