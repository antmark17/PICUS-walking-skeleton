
package it.picus.reporting.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SpringDataOptMeasureStatisticsRepository
        extends JpaRepository<
                OptMeasureStatisticsEntity,
                UUID
        > {

    Optional<OptMeasureStatisticsEntity>
            findByOrganizationIdAndMeasureIdAndReportYearAndReportQuarter(
                    UUID organizationId,
                    UUID measureId,
                    int reportYear,
                    int reportQuarter
            );

    List<OptMeasureStatisticsEntity>
            findByOrganizationIdOrderByReportYearDescReportQuarterDescIdAsc(
                    UUID organizationId
            );

    List<OptMeasureStatisticsEntity>
            findAllByOrderByReportYearDescReportQuarterDescIdAsc();
}
