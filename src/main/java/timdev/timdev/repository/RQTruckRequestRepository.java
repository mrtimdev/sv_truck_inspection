package timdev.timdev.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import timdev.timdev.entity.RQTruckRequest;
import timdev.timdev.enums.RQRequestStatus;
import timdev.timdev.enums.RQRequestType;

@Repository
public interface RQTruckRequestRepository extends JpaRepository<RQTruckRequest, Long> {
    List<RQTruckRequest> findByRequestTypeOrderByCreatedAtDesc(RQRequestType requestType);

    @Query("""
            select request
            from RQTruckRequest request
            where (:requestType is null or request.requestType = :requestType)
              and (:rqTruckId is null or request.rqTruck.id = :rqTruckId)
              and (:status is null or request.status = :status)
              and (:priority is null or :priority = '' or request.priority = :priority)
              and (:requestDateFrom is null or request.requestDate >= :requestDateFrom)
              and (:requestDateTo is null or request.requestDate <= :requestDateTo)
              and (:expectedDateFrom is null or request.expectedDate >= :expectedDateFrom)
              and (:expectedDateTo is null or request.expectedDate <= :expectedDateTo)
              and (
                    :keyword is null
                    or :keyword = ''
                    or lower(request.requestTitle) like lower(concat('%', :keyword, '%'))
                    or lower(coalesce(request.description, '')) like lower(concat('%', :keyword, '%'))
                    or lower(request.rqTruck.truckNumber) like lower(concat('%', :keyword, '%'))
              )
            order by request.createdAt desc
            """)
    List<RQTruckRequest> searchRequests(@Param("requestType") RQRequestType requestType,
                                        @Param("rqTruckId") Long rqTruckId,
                                        @Param("status") RQRequestStatus status,
                                        @Param("priority") String priority,
                                        @Param("keyword") String keyword,
                                        @Param("requestDateFrom") LocalDate requestDateFrom,
                                        @Param("requestDateTo") LocalDate requestDateTo,
                                        @Param("expectedDateFrom") LocalDate expectedDateFrom,
                                        @Param("expectedDateTo") LocalDate expectedDateTo);
}
