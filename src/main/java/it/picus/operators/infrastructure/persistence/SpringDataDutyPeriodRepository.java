package it.picus.operators.infrastructure.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataDutyPeriodRepository extends JpaRepository<DutyPeriodEntity, UUID> {
    List<DutyPeriodEntity> findByDateBetweenOrderByDateAscStartAsc(LocalDate from, LocalDate to);

    List<DutyPeriodEntity> findByOperatorIdAndDateBetweenOrderByDateAscStartAsc(UUID operatorId, LocalDate from, LocalDate to);
}
