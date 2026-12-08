package timdev.timdev.controller;

import java.util.List;
import org.springframework.web.bind.annotation.RequestParam;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import timdev.timdev.service.HrDriverDirectory;
import timdev.timdev.repository.DriverReminderPhoneRepository;

@Controller
@RequiredArgsConstructor
public class DriverWebController {
    private final HrDriverDirectory directory;
    private final DriverReminderPhoneRepository phones;

    @GetMapping("/admin/drivers")
    public String list() {
        return "drivers/list";
    }

    public record DriverRow(String employee, String name, String nativeName, String status, String plate, String phone, String warning,
                            Long driverId, List<String> phoneNumbers, String preferredPhone) {}

    @GetMapping("/admin/drivers/data")
    @ResponseBody
    public List<DriverRow> data(@RequestParam(defaultValue="") String search, @RequestParam(defaultValue="") String status,
            @RequestParam(defaultValue="") String licensePlate, @RequestParam(required=false) Long departmentId,
            @RequestParam(required=false) Long positionId, @RequestParam(required=false) Long costCenterId) {
        var filters = new HrDriverDirectory.Filters(search, status, licensePlate, departmentId, positionId, costCenterId);
        var drivers = directory.filtered(filters);
        // Another active driver outside the search results can claim the same truck.
        var assignments = filters.narrowsAssignments() && drivers.stream().anyMatch(d -> d.warning().isEmpty())
                ? directory.filtered(new HrDriverDirectory.Filters("", "ACTIVE", "", null, null, null)) : drivers;
        var preferences = phones.preferredNumbers();
        return drivers.stream().map(driver -> {
            String warning = driver.warning();
            if (warning.isEmpty()) warning = HrDriverDirectory.match(assignments, driver.licensePlate()).warning();
            var numbers = driver.phones();
            String preferred = preferences.get(driver.id());
            return new DriverRow(driver.employeeCode(), driver.latinName() == null ? driver.name() : driver.latinName(),
                    driver.name(), driver.status(), driver.currentTruck() == null ? null : driver.currentTruck().licensePlate(),
                    driver.phone(), warning, driver.id(), numbers,
                    preferred != null && numbers.contains(preferred) ? preferred : null);
        }).toList();
    }
}
