package timdev.timdev.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import timdev.timdev.entity.RQTruck;

@Repository
public interface RQTruckRepository extends JpaRepository<RQTruck, Long> {
    List<RQTruck> findAllByActiveTrueOrderByTruckNumberAsc();
    List<RQTruck> findAllByActiveTrueOrderByIdDesc();
    List<RQTruck> findAllByOrderByTruckNumberAsc();
    List<RQTruck> findAllByOrderByIdDesc();
    boolean existsByTruckNumber(String truckNumber);
    boolean existsByTruckNumberAndIdNot(String truckNumber, Long id);
}
