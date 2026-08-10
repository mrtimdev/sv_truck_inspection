package timdev.timdev.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import timdev.timdev.entity.TruckOilsReport;
import timdev.timdev.enums.OilStatus;

@Repository
public interface TruckOilsReportRepository extends JpaRepository<TruckOilsReport, Long> {

    Optional<TruckOilsReport> findTopByTruckIdOrderByIdDesc(Long truckId);

    @Query("""
            SELECT r FROM TruckOilsReport r
            WHERE (:truckId IS NULL OR r.truck.id = :truckId)
              AND (:fromDate IS NULL OR r.date >= :fromDate)
              AND (:toDate IS NULL OR r.date <= :toDate)
            """)
    Page<TruckOilsReport> findFiltered(
            @Param("truckId") Long truckId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);

    @Query("""
            SELECT r FROM TruckOilsReport r
            WHERE (:truckId IS NULL OR r.truck.id = :truckId)
              AND (:fromDate IS NULL OR r.date >= :fromDate)
              AND (:toDate IS NULL OR r.date <= :toDate)
              AND (:createdAtStartDate IS NULL OR FUNCTION('DATE', r.createdAt) >= :createdAtStartDate)
              AND (:createdAtEndDate IS NULL OR FUNCTION('DATE', r.createdAt) <= :createdAtEndDate)
              AND (:entryStatus IS NULL OR r.entryStatus = :entryStatus)
            """)
    Page<TruckOilsReport> findAllWithFilters(
            @Param("truckId") Long truckId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("createdAtStartDate") LocalDate createdAtStartDate,
            @Param("createdAtEndDate") LocalDate createdAtEndDate,
            @Param("entryStatus") OilStatus entryStatus,
            Pageable pageable);

    @Query("""
            SELECT r.entryStatus, COUNT(r)
            FROM TruckOilsReport r
            WHERE (:truckId IS NULL OR r.truck.id = :truckId)
              AND (:fromDate IS NULL OR r.date >= :fromDate)
              AND (:toDate IS NULL OR r.date <= :toDate)
              AND (:createdAtStartDate IS NULL OR FUNCTION('DATE', r.createdAt) >= :createdAtStartDate)
              AND (:createdAtEndDate IS NULL OR FUNCTION('DATE', r.createdAt) <= :createdAtEndDate)
            GROUP BY r.entryStatus
            """)
    List<Object[]> countByEntryStatusWithFilters(
            @Param("truckId") Long truckId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("createdAtStartDate") LocalDate createdAtStartDate,
            @Param("createdAtEndDate") LocalDate createdAtEndDate);

    @Query("""
            SELECT r.truck.id, r.truck.licensePlate, r.entryStatus, COUNT(r)
            FROM TruckOilsReport r
            WHERE (:truckId IS NULL OR r.truck.id = :truckId)
              AND (:fromDate IS NULL OR r.date >= :fromDate)
              AND (:toDate IS NULL OR r.date <= :toDate)
              AND (:createdAtStartDate IS NULL OR FUNCTION('DATE', r.createdAt) >= :createdAtStartDate)
              AND (:createdAtEndDate IS NULL OR FUNCTION('DATE', r.createdAt) <= :createdAtEndDate)
            GROUP BY r.truck.id, r.truck.licensePlate, r.entryStatus
            ORDER BY r.truck.licensePlate
            """)
    List<Object[]> countByTruckAndEntryStatusWithFilters(
            @Param("truckId") Long truckId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("createdAtStartDate") LocalDate createdAtStartDate,
            @Param("createdAtEndDate") LocalDate createdAtEndDate);

    @Query("""
            SELECT r FROM TruckOilsReport r
            WHERE (:truckId IS NULL OR r.truck.id = :truckId)
              AND (:fromDate IS NULL OR r.date >= :fromDate)
              AND (:toDate IS NULL OR r.date <= :toDate)
            """)
    List<TruckOilsReport> findFiltered(
            @Param("truckId") Long truckId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    List<TruckOilsReport> findTop10ByOrderByDateDesc();

    @Query("""
            SELECT r FROM TruckOilsReport r JOIN FETCH r.truck
            WHERE r.date <= :toDate
              AND r.status = timdev.timdev.enums.OilStatus.COMPLETED
            ORDER BY r.date, r.id
            """)
    List<TruckOilsReport> findCompletedThroughDate(@Param("toDate") LocalDate toDate);

    @Query("""
            SELECT r FROM TruckOilsReport r JOIN FETCH r.truck
            WHERE r.date <= :asOfDate
              AND r.status = timdev.timdev.enums.OilStatus.COMPLETED
              AND (:truckId IS NULL OR r.truck.id = :truckId)
              AND NOT EXISTS (
                  SELECT newer.id FROM TruckOilsReport newer
                  WHERE newer.truck.id = r.truck.id
                    AND newer.date <= :asOfDate
                    AND newer.status = timdev.timdev.enums.OilStatus.COMPLETED
                    AND (newer.date > r.date OR (newer.date = r.date AND newer.id > r.id))
              )
            """)
    List<TruckOilsReport> findLatestByTruckAsOf(
            @Param("truckId") Long truckId,
            @Param("asOfDate") LocalDate asOfDate);

    @Query("""
            SELECT DISTINCT r.truck.id FROM TruckOilsReport r
            WHERE r.date BETWEEN :fromDate AND :toDate
              AND r.status = timdev.timdev.enums.OilStatus.COMPLETED
              AND (:truckId IS NULL OR r.truck.id = :truckId)
            """)
    List<Long> findCompletedTruckIdsBetween(
            @Param("truckId") Long truckId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT r.truck.id, COUNT(r)
            FROM TruckOilsReport r
            WHERE (:fromDate IS NULL OR r.date >= :fromDate)
              AND (:toDate IS NULL OR r.date <= :toDate)
            GROUP BY r.truck.id
            """)
    List<Object[]> countReportsByTruckBetween(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

}
