package timdev.timdev.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import timdev.timdev.entity.TruckStatusHistory;

public interface TruckStatusHistoryRepository extends JpaRepository<TruckStatusHistory, Long> {
    List<TruckStatusHistory> findByTruckIdOrderByChangedAtDesc(Long truckId);
}
