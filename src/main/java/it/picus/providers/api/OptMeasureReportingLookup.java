package it.picus.providers.api;

import java.time.LocalDate;
import java.util.UUID;

public interface OptMeasureReportingLookup {
    boolean wasApprovedDuring(UUID organizationId, UUID measureId, LocalDate fromInclusive, LocalDate toExclusive);
}
