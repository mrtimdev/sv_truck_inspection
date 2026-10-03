package timdev.timdev.service;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashMap;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import timdev.timdev.entity.Truck;
import timdev.timdev.entity.TruckDistance;
import timdev.timdev.entity.User;
import timdev.timdev.repository.TruckDistanceRepository;

@AllArgsConstructor
@Service
public class TruckDistanceService {


    @Autowired
    private TruckDistanceRepository truckDistanceRepo;
    @Autowired
    private UserService userService;
    // ✅ Get all
    public List<TruckDistance> getAll() {
        return truckDistanceRepo.findAll();
    }

    public Page<TruckDistance> getAllPaged(Pageable pageable) {
        return truckDistanceRepo.findAll(pageable);
    }

    // ✅ Find by ID
    public Optional<TruckDistance> findById(Long id) {
        return truckDistanceRepo.findById(id);
    }

    // ✅ Find by Truck
    public List<TruckDistance> findByTruck(Truck truck) {
        return truckDistanceRepo.findByTruck(truck);
    }

    // ✅ Find by Date
    public List<TruckDistance> findByDate(LocalDate date) {
        return truckDistanceRepo.findByDate(date);
    }

    // ✅ Find by Date Range
    public List<TruckDistance> findByDateRange(LocalDate start, LocalDate end) {
        return truckDistanceRepo.findByDateBetween(start, end);
    }

    public List<TruckDistance> findAllById(List<Long> ids) {
        return truckDistanceRepo.findAllById(ids);
    }


    // ✅ Save (create or update)
    @Transactional
    public TruckDistance save(TruckDistance truckDistance) {
        User currentUser = userService.getCurrentUser();

        if (truckDistance.getId() == null) {
            // New record
            truckDistance.setCreatedBy(currentUser);
            truckDistance.setUpdatedBy(currentUser);
        } else {
            // Existing record being updated
            truckDistance.setUpdatedBy(currentUser);
        }

        return truckDistanceRepo.save(truckDistance);
    }

    @Transactional
    public void delete(Long id) {
        truckDistanceRepo.deleteById(id);
    }


    @Transactional
    public List<TruckDistance> saveAll(List<TruckDistance> truckDistances) {
        return truckDistanceRepo.saveAll(truckDistances);
    }




    public record ImportResult(int imported, int skipped) {}
    private record ImportKey(LocalDate date, Long truckId, Double distance) {}

    @Transactional(rollbackOn = Exception.class)
    public ImportResult importAndSaveFromExcel(MultipartFile file, TruckService truckService) throws Exception {
        List<TruckDistance> parsed = importFromExcel(file, truckService);
        // Serialize imports for the same trucks and use a consistent lock order.
        Map<Long, Truck> trucks = new LinkedHashMap<>();
        for (Long id : parsed.stream().map(td -> td.getTruck().getId()).distinct().sorted().toList()) {
            trucks.put(id, truckService.lockById(id));
        }
        java.util.Set<ImportKey> seen = new java.util.HashSet<>();
        List<TruckDistance> distances = new ArrayList<>();
        for (TruckDistance td : parsed) {
            Long truckId = td.getTruck().getId();
            ImportKey key = new ImportKey(td.getDate(), truckId, td.getDistance());
            if (seen.add(key) && !truckDistanceRepo.existsByDateAndTruckIdAndDistance(
                    td.getDate(), truckId, td.getDistance())) {
                td.setTruck(trucks.get(truckId));
                distances.add(td);
            }
        }
        if (!distances.isEmpty()) {
            truckDistanceRepo.saveAllAndFlush(distances);
        }
        // Compute from persisted records, avoiding Truck lifecycle callbacks and loading all distances.
        truckService.syncCurrentKm(new ArrayList<>(trucks.keySet()));
        return new ImportResult(distances.size(), parsed.size() - distances.size());
    }

    public List<TruckDistance> importFromExcel(MultipartFile file, TruckService truckService) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select a non-empty Excel file (.xlsx).");
        }
        List<TruckDistance> distances = new ArrayList<>();
        User currentUser = userService.getCurrentUser();
        DataFormatter formatter = new DataFormatter(Locale.ENGLISH);
        try (InputStream is = file.getInputStream(); Workbook workbook = new XSSFWorkbook(is)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new IllegalArgumentException("The workbook has no worksheets.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) continue;
                boolean blank = true;
                for (Cell cell : row) {
                    if (!formatter.formatCellValue(cell).trim().isEmpty()) {
                        blank = false;
                        break;
                    }
                }
                if (blank) continue;
                try {
                    TruckDistance td = new TruckDistance();
                    Cell dateCell = row.getCell(1);
                    String dateText = formatter.formatCellValue(dateCell).trim();
                    if (dateText.isEmpty()) throw new IllegalArgumentException("Date is required (column B).");
                    if (dateCell.getCellType() == CellType.NUMERIC) {
                        if (!DateUtil.isValidExcelDate(dateCell.getNumericCellValue())) {
                            throw new IllegalArgumentException("Invalid Excel date (column B).");
                        }
                        td.setDate(dateCell.getLocalDateTimeCellValue().toLocalDate());
                    } else {
                        td.setDate(parseImportDate(dateText));
                    }
                    String truckNumber = formatter.formatCellValue(row.getCell(2)).trim();
                    if (truckNumber.isEmpty()) throw new IllegalArgumentException("Truck is required (column C).");
                    td.setTruck(truckService.getByLicensePlate(truckNumber)
                            .orElseThrow(() -> new IllegalArgumentException("Truck not found: " + truckNumber)));
                    Cell distanceCell = row.getCell(3);
                    String distanceText = formatter.formatCellValue(distanceCell).trim();
                    if (distanceText.isEmpty()) throw new IllegalArgumentException("Distance is required (column D).");
                    double distance = distanceCell.getCellType() == CellType.NUMERIC
                            ? distanceCell.getNumericCellValue()
                            : Double.parseDouble(distanceText.replace(",", "").replaceAll("(?i)\\s*km$", "").trim());
                    if (!Double.isFinite(distance) || distance <= 0) {
                        throw new IllegalArgumentException("Distance must be a finite number greater than 0 (column D).");
                    }
                    td.setDistance(distance);
                    td.setCreatedBy(currentUser);
                    td.setUpdatedBy(currentUser);
                    distances.add(td);
                } catch (RuntimeException e) {
                    throw new IllegalArgumentException("Row " + (i + 1) + ": " + e.getMessage(), e);
                }
            }
        }
        if (distances.isEmpty()) throw new IllegalArgumentException("The file contains no distance records.");
        return distances;
    }

    private LocalDate parseImportDate(String text) {
        String[] patterns = {"dd-MMM-uu", "dd/MM/uu", "dd/MM/uuuu", "uuuu-MM-dd", "MM/dd/uuuu"};
        for (String pattern : patterns) {
            try {
                return LocalDate.parse(text, DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)
                        .withResolverStyle(java.time.format.ResolverStyle.STRICT)
                        .withChronology(java.time.chrono.IsoChronology.INSTANCE));
            } catch (DateTimeParseException ignored) {
                // Try the next supported format.
            }
        }
        throw new IllegalArgumentException("Unsupported or invalid date: " + text + " (column B).");
    }


    public Page<TruckDistance> getAllWithPageable(Pageable pageable, Long truckId, LocalDate from, LocalDate to) {
        return truckDistanceRepo.findFiltered(truckId, from, to, pageable);
    }
    public List<TruckDistance> getAllFiltered(Long truckId, LocalDate from, LocalDate to, Sort sort) {
        return truckDistanceRepo.findFiltered(truckId, from, to, sort);
    }

    public Double getTotalDistanceFromDate(Long truckId, LocalDate selectedDate) {
        Double totalDistance = truckDistanceRepo.getTotalDistanceFromDate(truckId, selectedDate);
        return totalDistance != null ? totalDistance : 0.0;
    }
}
