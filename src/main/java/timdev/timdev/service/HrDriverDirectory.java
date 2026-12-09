package timdev.timdev.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Service
public class HrDriverDirectory {
    private final RestClient client;
    private final String key;

    public HrDriverDirectory(@Value("${hr.drivers.url:http://localhost:8083/api/drivers}") String url,
                             @Value("${hr.drivers.key:}") String configuredKey) throws IOException {
        URI uri = URI.create(url);
        if (!"https".equals(uri.getScheme()) && !("http".equals(uri.getScheme())
                && Set.of("localhost","127.0.0.1","[::1]").contains(uri.getHost()))) {
            throw new IllegalArgumentException("HR directory requires HTTPS or localhost");
        }
        Path file = Path.of("../MTProto-Telethon/secrets/hr-drivers.key");
        key = configuredKey.isBlank() && Files.isRegularFile(file) ? Files.readString(file).strip() : configuredKey.strip();
        var transport = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NEVER).build());
        transport.setReadTimeout(Duration.ofSeconds(8));
        client = RestClient.builder().baseUrl(url).requestFactory(transport).build();
    }

    @JsonIgnoreProperties(ignoreUnknown=true)
    public record CurrentTruck(Long id, String licensePlate) {}
    @JsonIgnoreProperties(ignoreUnknown=true)
    public record Entry(Long id, String employeeCode, String name, String latinName, String status,
                        List<String> phoneNumbers, String licensePlate, CurrentTruck currentTruck, String telegramUsername) {
        public Entry(Long id, String employeeCode, String name, String latinName, String status,
                     List<String> phoneNumbers, String licensePlate, CurrentTruck currentTruck) {
            this(id, employeeCode, name, latinName, status, phoneNumbers, licensePlate, currentTruck, null);
        }

        public String displayName() {
            String value = latinName == null || latinName.isBlank() ? name : latinName;
            return value == null ? "" : org.thymeleaf.util.StringUtils.capitalizeWords(value.toLowerCase(java.util.Locale.ROOT));
        }

        public String phone() {
            return phones().stream().findFirst().orElse("");
        }

        public List<String> phones() {
            if (phoneNumbers == null) return List.of();
            var valid = new LinkedHashSet<String>();
            for (String raw : phoneNumbers) {
                if (raw == null) continue;
                String n = raw.strip().replaceAll("[\\s().-]", "");
                if (n.startsWith("00")) n = "+" + n.substring(2);
                else if (n.startsWith("0")) n = "+855" + n.substring(1);
                else if (n.startsWith("855")) n = "+" + n;
                if (n.startsWith("+855") ? n.matches("\\+855[1-9][0-9]{7,8}") : n.matches("\\+[1-9][0-9]{6,14}")) valid.add(n);
            }
            return List.copyOf(valid);
        }
        public Entry withPreferredPhone(String preferred) {
            if (preferred == null) return this;
            var ordered = new ArrayList<>(phones());
            if (!ordered.remove(preferred)) return this;
            ordered.add(0, preferred);
            return new Entry(id, employeeCode, name, latinName, status, ordered, licensePlate, currentTruck, telegramUsername);
        }

        public boolean isCurrentFor(String plate) {
            String key = plateKey(plate);
            return "ACTIVE".equals(status) && id != null && currentTruck != null && currentTruck.id() != null
                    && !key.isEmpty() && key.equals(plateKey(licensePlate)) && key.equals(plateKey(currentTruck.licensePlate()));
        }
        public String warning() {
            if (!"ACTIVE".equals(status)) return "Driver employment status: " + status;
            if (id == null || currentTruck == null || currentTruck.id() == null || plateKey(licensePlate).isEmpty()
                    || !plateKey(licensePlate).equals(plateKey(currentTruck.licensePlate()))) return "Current truck missing or plate mismatch in HR.";
            return phone().isEmpty() ? "Driver phone number is missing or invalid." : "";
        }
    }
    @JsonIgnoreProperties(ignoreUnknown=true)
    private record DriverPage(List<Entry> drivers, int page, int totalPages) {}

    public record Filters(String search, String status, String licensePlate, Long departmentId, Long positionId, Long costCenterId) {
        public boolean narrowsAssignments() {
            return !search.isBlank() || !licensePlate.isBlank() || departmentId != null || positionId != null || costCenterId != null;
        }
    }

    public List<Entry> all() {
        return filtered(new Filters("", "", "", null, null, null));
    }

    public List<Entry> filtered(Filters filters) {
        var statuses = List.of("ACTIVE", "INACTIVE", "SUSPENDED", "TERMINATED");
        if (!filters.status.isEmpty() && !statuses.contains(filters.status))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid employment status");
        if (filters.licensePlate.length() > 50)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Truck plate exceeds 50 characters");
        var entries = new LinkedHashMap<Long,Entry>();
        try {
            for (String status : filters.status.isEmpty() ? statuses : List.of(filters.status)) {
                int index = 0;
                DriverPage page;
                do {
                    int requested = index++;
                    page = client.get().uri(b -> {
                        b.queryParam("status", status).queryParam("size", 100).queryParam("page", requested);
                        var values = new HashMap<String, Object>();
                        if (!filters.search.isBlank()) values.put("search", filters.search.strip());
                        if (!filters.licensePlate.isBlank()) values.put("licensePlate", filters.licensePlate.strip());
                        if (filters.departmentId != null) values.put("departmentId", filters.departmentId);
                        if (filters.positionId != null) values.put("positionId", filters.positionId);
                        if (filters.costCenterId != null) values.put("costCenterId", filters.costCenterId);
                        values.keySet().forEach(name -> b.queryParam(name, "{" + name + "}"));
                        return b.build(values);
                    }).header("X-API-KEY",key).retrieve().body(DriverPage.class);
                    if (page == null || page.drivers == null || page.page != requested) throw new IllegalStateException();
                    for (Entry e : page.drivers) entries.put(e.id, e);
                } while (index < page.totalPages);
            }
        } catch (RuntimeException failure) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"HR driver directory unavailable");
        }
        return List.copyOf(entries.values());
    }

    private static String plateKey(String plate) {
        return plate == null ? "" : plate.strip().toUpperCase(Locale.ROOT);
    }

    public record Assignment(Entry driver, String warning) {}
    public static Assignment match(List<Entry> entries, String plate) {
        var matched = entries.stream().filter(e -> !plateKey(plate).isEmpty() && (plateKey(plate).equals(plateKey(e.licensePlate))
                || e.currentTruck != null && plateKey(plate).equals(plateKey(e.currentTruck.licensePlate)))).toList();
        var active = matched.stream().filter(e -> "ACTIVE".equals(e.status)).toList();
        if (active.size() > 1) return new Assignment(null, "Multiple active HR drivers claim this truck.");
        if (matched.isEmpty()) return new Assignment(null, "No current driver assignment found in HR for this truck.");
        Entry driver = active.isEmpty() ? matched.get(0) : active.get(0);
        return new Assignment(driver, driver.warning());
    }
}
