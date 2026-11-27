package it.picus.reporting.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuarterlyReportRepository {

    StoredQuarterlyReport create(QuarterlyReport report);

    Optional<StoredQuarterlyReport> findById(UUID reportId);

    Optional<StoredQuarterlyReport> findByOperatorAndPeriod(
            UUID operatorId,
            ReportingPeriod period
    );

    List<StoredQuarterlyReport> findByOperatorId(UUID operatorId);

    List<StoredQuarterlyReport> findAll();

    StoredQuarterlyReport save(
            QuarterlyReport report,
            long expectedVersion
    );
}
