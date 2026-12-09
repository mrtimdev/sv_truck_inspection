package timdev.timdev.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import timdev.timdev.enums.PlanningStatus;
import timdev.timdev.entity.Truck;




@Repository
public interface TruckRepository extends JpaRepository<Truck, Long> {

    // Serialize fleet-wide manual queue requests on a stable row before reading pending jobs.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<Truck> findFirstByOrderByIdAsc();

    @Query("SELECT t.id FROM Truck t WHERE t.id > :afterId AND t.id <= :maxId ORDER BY t.id")
    List<Long> findSyncIds(@Param("afterId") Long afterId, @Param("maxId") Long maxId, Pageable pageable);

    @Query("SELECT COALESCE(MAX(t.id), 0) FROM Truck t")
    Long findMaxId();

    long countByIdLessThanEqual(Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Truck t WHERE t.id = :id")
    Optional<Truck> lockById(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        UPDATE trucks SET current_km = COALESCE(
            (SELECT SUM(d.distance) FROM truck_distances d WHERE d.truck_id = trucks.id), 0),
            updated_at = CURRENT_TIMESTAMP
        WHERE id IN (:ids)
        """, nativeQuery = true)
    int syncCurrentKm(@Param("ids") List<Long> ids);

    @Query("select t from Truck t where not exists (select d.id from Driver d where d.truck = t and (:driverId is null or d.id <> :driverId)) order by t.licensePlate")
    List<Truck> availableForDriver(@Param("driverId") Long driverId);

    @Query("select t from Truck t join fetch t.driver")
    List<Truck> findWithAssignedDriver();

    // Check by both together
    boolean existsByLicensePlateAndCode(String licensePlate, String code);
    // (Optional) Check by either one
    boolean existsByLicensePlateOrCode(String licensePlate, String code);

    Optional<Truck> findByLicensePlate(String licensePlate);
    boolean existsByLicensePlate(String licensePlate);
    boolean existsByCode(String code);


    List<Truck> findByLicensePlateContainingIgnoreCase(String licensePlate);

    @Query("""
        SELECT t FROM Truck t
        WHERE (:query IS NULL OR LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(t.modelName) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(t.groupName) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(t.yearOfManufacture) LIKE LOWER(CONCAT('%', :query, '%')))
    """)
    List<Truck> advancedFilter(@Param("query") String query);

    Page<Truck> findByLicensePlateContainingIgnoreCase(String licensePlate, Pageable pageable);

    // Find all trucks that require fat and oil
    List<Truck> findByRequiredFatOilTrue();
    
    List<Truck> findByRequiredFatOilFalse();
    
    List<Truck> findByRequiredFatOil(Boolean requiredFatOil);


    // Inspection methods
    List<Truck> findByRequiredInspectionTrue();
    List<Truck> findByRequiredInspectionFalse();
    List<Truck> findByRequiredInspection(Boolean requiredInspection);

    @Query("""
        SELECT t FROM Truck t
        WHERE t.id NOT IN (
            SELECT p.truck.id FROM PlanningRepairMaintenance p
            WHERE p.status IN :statuses
        )
    """)
    List<Truck> findWithoutActivePlans(@Param("statuses") List<PlanningStatus> statuses);

}
