package timdev.timdev.enums;

import java.util.EnumSet;
import java.util.Set;

public enum PermissionType {
    DASHBOARD_FATS_OILS("Dashboard", "Dashboard Fats/Oils"),
    TRUCK_FATS_SHOOT("Trucks", "បាញ់ខ្លាញ់"),
    TRUCK_OILS_CHANGE("Trucks", "ប្តូរប្រេង"),
    FAT_OIL_MONITOR("Trucks", "Fats/Oils Monitor"),
    TRUCK_DISTANCES("Trucks", "Truck Distances"),
    TRUCKS_MANAGE("Trucks", "All Trucks"),
    INSPECTIONS_MANAGE("Inspections", "Truck Inspections"),
    TRUCKS_FOR_INSPECTIONS("Inspections", "Trucks For Inspections"),
    FATS_REPORTS("Reports", "របាយការណ៍បាញ់ខ្លាញ់"),
    FATS_STATUS_REPORT("Reports", "របាយការណ៍ស្ថានភាពបាញ់ខ្លាញ់"),
    OILS_REPORTS("Reports", "របាយការណ៍ប្ដូរប្រេង"),
    OILS_STATUS_REPORT("Reports", "របាយការណ៍ស្ថានភាពប្ដូរប្រេង"),
    FAT_OIL_REQUEST_REPORT("Reports", "Fats/Oils Pending & Approve"),
    FAT_OIL_REQUESTED("Reports", "Fats/Oils Requested (View Only)"),
    INSPECTIONS_REPORTS("Reports", "Inspections Reports"),
    PM_PLANNING("PM", "PM Planning"),
    PM_REPORT("PM", "PM Report"),
    PM_BULK_CREATE("PM", "Bulk Create PM"),
    PM_IMPORT("PM", "PM Import"),
    PM_TEMPLATE("PM", "PM Template"),
    REQUEST_DASHBOARD("Requests", "Request Dashboard"),
    REQUEST_REPAIR("Requests", "Request Repair List"),
    REQUEST_REPAIR_MANAGE("Requests", "Add/Edit Request Repair List"),
    REQUEST_SPARE_PART("Requests", "Request Spare Part List"),
    REQUEST_SPARE_PART_MANAGE("Requests", "Add/Edit Request Spare Part List"),
    REQUEST_EXPECTED_DATE("Requests", "Update ថ្ងៃរំពឹងទុក"),
    REQUEST_REPORTS("Requests", "Request Reports"),
    REQUEST_SETTINGS("Requests", "Request Settings"),
    USERS_MANAGE("Users & Drivers", "Users"),
    SETTINGS_MANAGE("Settings", "Settings");

    private final String group;
    private final String label;

    PermissionType(String group, String label) {
        this.group = group;
        this.label = label;
    }

    public String getGroup() {
        return group;
    }

    public String getLabel() {
        return label;
    }

    public static Set<PermissionType> defaultsForRole(RoleType role) {
        if (role == null) {
            return EnumSet.noneOf(PermissionType.class);
        }

        return switch (role) {
            case ADMIN -> EnumSet.allOf(PermissionType.class);
            case MANAGER, SUPERVISOR -> EnumSet.of(
                    DASHBOARD_FATS_OILS,
                    TRUCK_FATS_SHOOT,
                    TRUCK_OILS_CHANGE,
                    FAT_OIL_MONITOR,
                    TRUCK_DISTANCES,
                    TRUCKS_MANAGE,
                    INSPECTIONS_MANAGE,
                    TRUCKS_FOR_INSPECTIONS,
                    FATS_REPORTS,
                    FATS_STATUS_REPORT,
                    OILS_REPORTS,
                    OILS_STATUS_REPORT,
                    FAT_OIL_REQUEST_REPORT,
                    FAT_OIL_REQUESTED,
                    INSPECTIONS_REPORTS,
                    PM_PLANNING,
                    PM_REPORT,
                    PM_BULK_CREATE,
                    PM_IMPORT,
                    PM_TEMPLATE,
                    REQUEST_DASHBOARD,
                    REQUEST_REPAIR,
                    REQUEST_REPAIR_MANAGE,
                    REQUEST_SPARE_PART,
                    REQUEST_SPARE_PART_MANAGE,
                    REQUEST_EXPECTED_DATE,
                    REQUEST_REPORTS,
                    REQUEST_SETTINGS,
                    USERS_MANAGE,
                    SETTINGS_MANAGE
            );
            case USER, REPAIRMAN -> EnumSet.of(
                    DASHBOARD_FATS_OILS,
                    TRUCK_FATS_SHOOT,
                    TRUCK_OILS_CHANGE,
                    FAT_OIL_MONITOR,
                    FAT_OIL_REQUESTED,
                    TRUCK_DISTANCES,
                    INSPECTIONS_MANAGE,
                    PM_PLANNING,
                    PM_REPORT,
                    REQUEST_REPAIR,
                    REQUEST_REPAIR_MANAGE,
                    REQUEST_SPARE_PART,
                    REQUEST_SPARE_PART_MANAGE
            );
        };
    }
}
