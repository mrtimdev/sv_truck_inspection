package timdev.timdev.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import timdev.timdev.entity.RQRequestSetting;

public interface RQRequestSettingRepository extends JpaRepository<RQRequestSetting, Long> {
    Optional<RQRequestSetting> findFirstByOrderByIdAsc();
}
