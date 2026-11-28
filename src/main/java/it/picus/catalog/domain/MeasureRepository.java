package it.picus.catalog.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MeasureRepository {
    Measure save(Measure measure);
    Optional<Measure> findById(UUID id);
    Optional<Measure> findByNameKey(String nameKey);
    List<Measure> findAll();
    List<Measure> findActive();
}
