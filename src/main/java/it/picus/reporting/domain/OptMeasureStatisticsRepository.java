
package it.picus.reporting.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OptMeasureStatisticsRepository {

    StoredOptMeasureStatistics create(
            OptMeasureStatistics statistics
    );

    Optional<StoredOptMeasureStatistics> findById(
            UUID id
    );

    Optional<StoredOptMeasureStatistics> findByKey(
            UUID organizationId,
            UUID measureId,
            ReportingPeriod period
    );

    List<StoredOptMeasureStatistics> findByOrganizationId(
            UUID organizationId
    );

    List<StoredOptMeasureStatistics> findAll();

    StoredOptMeasureStatistics save(
            OptMeasureStatistics statistics,
            long expectedVersion
    );
}
