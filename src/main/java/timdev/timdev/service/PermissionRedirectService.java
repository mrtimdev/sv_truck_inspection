package timdev.timdev.service;

import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

@Service
public class PermissionRedirectService {

    private static final String FALLBACK_PATH = "/access-denied";

    private record ModuleRoute(String authority, String path) {}

    private static final List<ModuleRoute> MODULE_ROUTES = List.of(
            new ModuleRoute("DASHBOARD_FATS_OILS", "/dashboard/maintenance"),
            new ModuleRoute("TRUCK_FATS_SHOOT", "/admin/trucks/shoot/fats"),
            new ModuleRoute("TRUCK_OILS_CHANGE", "/admin/trucks/change/oils"),
            new ModuleRoute("FAT_OIL_MONITOR", "/admin/trucks/fats-oils/monitoring"),
            new ModuleRoute("TRUCK_DISTANCES", "/truck-distances"),
            new ModuleRoute("TRUCKS_MANAGE", "/admin/trucks"),
            new ModuleRoute("INSPECTIONS_MANAGE", "/inspections"),
            new ModuleRoute("TRUCKS_FOR_INSPECTIONS", "/admin/trucks-inspection"),
            new ModuleRoute("FATS_REPORTS", "/admin/trucks/fats/reports"),
            new ModuleRoute("FATS_STATUS_REPORT", "/admin/trucks/fats-status-report"),
            new ModuleRoute("OILS_REPORTS", "/admin/trucks/oils/reports"),
            new ModuleRoute("OILS_STATUS_REPORT", "/admin/trucks/oils-status-report"),
            new ModuleRoute("FAT_OIL_REQUEST_REPORT", "/admin/trucks/fats-oils/request-pending-and-approve"),
            new ModuleRoute("FAT_OIL_REQUESTED", "/admin/trucks/fats-oils/requested"),
            new ModuleRoute("INSPECTIONS_REPORTS", "/inspections/reports"),
            new ModuleRoute("PM_PLANNING", "/maintenance"),
            new ModuleRoute("PM_REPORT", "/maintenance/history"),
            new ModuleRoute("PM_BULK_CREATE", "/maintenance/bulk"),
            new ModuleRoute("PM_IMPORT", "/maintenance/import"),
            new ModuleRoute("PM_TEMPLATE", "/maintenance/template"),
            new ModuleRoute("REQUEST_DASHBOARD", "/requests/module-2/dashboard"),
            new ModuleRoute("REQUEST_REPAIR", "/requests/module-2/repair/list"),
            new ModuleRoute("REQUEST_REPAIR_MANAGE", "/requests/module-2/repair/list"),
            new ModuleRoute("REQUEST_SPARE_PART", "/requests/module-2/spare-part/list"),
            new ModuleRoute("REQUEST_SPARE_PART_MANAGE", "/requests/module-2/spare-part/list"),
            new ModuleRoute("REQUEST_EXPECTED_DATE", "/requests/module-2/repair/list"),
            new ModuleRoute("REQUEST_REPORTS", "/requests/module-2/reports"),
            new ModuleRoute("REQUEST_SETTINGS", "/requests/module-2/settings/trucks"),
            new ModuleRoute("USERS_MANAGE", "/admin/users"),
            new ModuleRoute("SETTINGS_MANAGE", "/fats-oils-settings")
    );

    public String resolveRedirectPath(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return "/auth/login";
        }

        return MODULE_ROUTES.stream()
                .filter(route -> hasAuthority(authentication, route.authority()))
                .map(ModuleRoute::path)
                .findFirst()
                .orElse(FALLBACK_PATH);
    }

    private boolean hasAuthority(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority::equals);
    }
}
