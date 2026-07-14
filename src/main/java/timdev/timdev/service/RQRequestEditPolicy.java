package timdev.timdev.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.AllArgsConstructor;
import timdev.timdev.entity.RQRequestSetting;
import timdev.timdev.entity.RQTruckRequest;
import timdev.timdev.entity.User;
import timdev.timdev.enums.RQRequestEditPeriodUnit;
import timdev.timdev.repository.RQRequestSettingRepository;

@Service
@AllArgsConstructor
public class RQRequestEditPolicy {

    private final RQRequestSettingRepository settingRepository;

    @Transactional
    public RQRequestSetting getSetting() {
        return settingRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> settingRepository.save(new RQRequestSetting()));
    }

    @Transactional
    public RQRequestSetting save(int value, RQRequestEditPeriodUnit unit) {
        if (value < 1) {
            throw new IllegalArgumentException("The edit/delete period must be at least 1.");
        }
        if (unit == null) {
            throw new IllegalArgumentException("Please select a period unit.");
        }

        RQRequestSetting setting = getSetting();
        setting.setEditDeletePeriodValue(value);
        setting.setEditDeletePeriodUnit(unit);
        return settingRepository.save(setting);
    }

    @Transactional(readOnly = true)
    public boolean canModify(RQTruckRequest request, User user) {
        if (request == null || user == null || user.getId() == null || request.getCreatedBy() == null
                || !user.getId().equals(request.getCreatedBy().getId())
                || request.getCreatedAt() == null) {
            return false;
        }

        RQRequestSetting setting = settingRepository.findFirstByOrderByIdAsc()
                .orElseGet(RQRequestSetting::new);
        LocalDateTime deadline = calculateDeadline(request.getCreatedAt(), setting);
        return !LocalDateTime.now().isAfter(deadline);
    }

    private LocalDateTime calculateDeadline(LocalDateTime createdAt, RQRequestSetting setting) {
        int value = Math.max(1, setting.getEditDeletePeriodValue());
        RQRequestEditPeriodUnit unit = setting.getEditDeletePeriodUnit() == null
                ? RQRequestEditPeriodUnit.HOURS
                : setting.getEditDeletePeriodUnit();

        return switch (unit) {
            case HOURS -> createdAt.plusHours(value);
            case DAYS -> createdAt.plusDays(value);
            case WEEKS -> createdAt.plusWeeks(value);
            case MONTHS -> createdAt.plusMonths(value);
        };
    }
}
