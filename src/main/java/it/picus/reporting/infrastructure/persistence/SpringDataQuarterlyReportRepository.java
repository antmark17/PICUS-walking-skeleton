package it.picus.reporting.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataQuarterlyReportRepository
        extends JpaRepository<QuarterlyReportEntity, UUID> {

    Optional<QuarterlyReportEntity>
    findByOperatorIdAndReportYearAndReportQuarter(
            UUID operatorId,
            int reportYear,
            int reportQuarter
    );

    List<QuarterlyReportEntity>
    findByOperatorIdOrderByReportYearDescReportQuarterDesc(
            UUID operatorId
    );

    List<QuarterlyReportEntity>
    findAllByOrderByReportYearDescReportQuarterDesc();
}
