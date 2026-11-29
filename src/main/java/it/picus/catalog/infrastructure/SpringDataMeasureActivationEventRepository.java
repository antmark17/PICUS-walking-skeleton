package it.picus.catalog.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SpringDataMeasureActivationEventRepository
        extends JpaRepository<
                MeasureActivationEventEntity,
                UUID
        > {

    List<MeasureActivationEventEntity>
            findByMeasureIdOrderByMeasureVersionAsc(
                    UUID measureId
            );
}