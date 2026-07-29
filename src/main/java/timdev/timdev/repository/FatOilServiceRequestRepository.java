package timdev.timdev.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import timdev.timdev.entity.FatOilServiceRequest;
import timdev.timdev.enums.FatOilRequestType;

public interface FatOilServiceRequestRepository extends JpaRepository<FatOilServiceRequest, Long> {

    boolean existsByTruckIdAndTypeAndLatestReportId(
            Long truckId,
            FatOilRequestType type,
            Long latestReportId);

    Optional<FatOilServiceRequest> findTopByTruckIdAndTypeAndLatestReportIdOrderByCreatedAtDesc(
            Long truckId,
            FatOilRequestType type,
            Long latestReportId);

    @EntityGraph(attributePaths = {"truck", "requester"})
    List<FatOilServiceRequest> findAllByOrderByCreatedAtDesc();
}
