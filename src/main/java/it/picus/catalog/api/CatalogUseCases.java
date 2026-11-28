package it.picus.catalog.api;

import java.util.List;
import java.util.UUID;

public interface CatalogUseCases {
    List<MeasureView> listActiveMeasures();
    List<MeasureView> listForBanco();
    MeasureView createMeasure(MeasureCommand command);
    MeasureView updateMeasure(UUID id, long expectedVersion, MeasureCommand command);
    MeasureView setMeasureActive(UUID id, long expectedVersion, boolean active);
}
