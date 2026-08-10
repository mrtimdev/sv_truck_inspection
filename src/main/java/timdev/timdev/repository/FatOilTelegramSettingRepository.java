package timdev.timdev.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import timdev.timdev.entity.FatOilTelegramSetting;

public interface FatOilTelegramSettingRepository extends JpaRepository<FatOilTelegramSetting, Long> {
    Optional<FatOilTelegramSetting> findFirstByOrderByIdAsc();
}
