package it.picus.reporting.api;

import java.util.Optional;
import java.util.UUID;

public interface MeasureLookup {

    Optional<MeasureSummaryDto> findById(
            UUID measureId
    );
}