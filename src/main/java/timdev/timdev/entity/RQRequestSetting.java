package timdev.timdev.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import timdev.timdev.enums.RQRequestEditPeriodUnit;

@Entity
@Table(name = "rq_request_settings")
public class RQRequestSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int editDeletePeriodValue = 1;

    @Enumerated(EnumType.STRING)
    private RQRequestEditPeriodUnit editDeletePeriodUnit = RQRequestEditPeriodUnit.HOURS;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public int getEditDeletePeriodValue() {
        return editDeletePeriodValue;
    }

    public void setEditDeletePeriodValue(int editDeletePeriodValue) {
        this.editDeletePeriodValue = editDeletePeriodValue;
    }

    public RQRequestEditPeriodUnit getEditDeletePeriodUnit() {
        return editDeletePeriodUnit;
    }

    public void setEditDeletePeriodUnit(RQRequestEditPeriodUnit editDeletePeriodUnit) {
        this.editDeletePeriodUnit = editDeletePeriodUnit;
    }
}
