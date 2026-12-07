package timdev.timdev.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;
import java.util.List;
import timdev.timdev.dto.DriverListRow;
import timdev.timdev.entity.Driver;
import timdev.timdev.entity.Truck;

public interface DriverRepository extends JpaRepository<Driver, Long> {
    
    @Query("""
            select new timdev.timdev.dto.DriverListRow(d.id, concat(d.firstName, ' ', d.lastName),
                d.nativeName, d.phone, d.telegramUsername, t.licensePlate)
            from Driver d left join d.truck t order by d.id
            """)
    List<DriverListRow> findListRows();

    boolean existsByPhone(String phone);
    boolean existsByTruck(Truck truck);

    Driver findByPhone(String phone);
}
