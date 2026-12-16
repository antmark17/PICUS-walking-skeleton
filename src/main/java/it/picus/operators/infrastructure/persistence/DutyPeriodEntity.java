package it.picus.operators.infrastructure.persistence;

import it.picus.operators.api.DutyPeriod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "operator_duty_periods", indexes = @Index(name = "idx_duty_operator_day", columnList = "operator_id,duty_date"))
public class DutyPeriodEntity {
    @Id UUID id;
    @Column(name = "operator_id", nullable = false, updatable = false) UUID operatorId;
    @Column(name = "duty_date", nullable = false) LocalDate date;
    @Column(name = "start_time", nullable = false) LocalTime start;
    @Column(name = "end_time", nullable = false) LocalTime end;
    @Version Long version;

    protected DutyPeriodEntity() {}

    public DutyPeriodEntity(UUID operatorId) {
        this.id = UUID.randomUUID();
        this.operatorId = operatorId;
    }

    public void reschedule(LocalDate date, LocalTime start, LocalTime end) {
        this.date = date;
        this.start = start;
        this.end = end;
    }

    public UUID id() { return id; }
    public UUID operatorId() { return operatorId; }
    public long version() { return version == null ? 0 : version; }

    public DutyPeriod toPeriod() {
        return new DutyPeriod(id, operatorId, date, start, end, version());
    }
}
