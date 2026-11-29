package it.picus.catalog.infrastructure;

import it.picus.catalog.domain.MeasureActivationEvent;
import it.picus.catalog.domain.MeasureActivationHistoryRepository;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Repository
@Transactional(readOnly = true)
public class JpaMeasureActivationHistoryRepositoryAdapter
        implements MeasureActivationHistoryRepository {

    private final SpringDataMeasureActivationEventRepository
            repository;

    public JpaMeasureActivationHistoryRepositoryAdapter(

            SpringDataMeasureActivationEventRepository
                    repository

    ) {

        this.repository = repository;
    }

    @Override
    @Transactional
    public void append(

            MeasureActivationEvent event

    ) {

        Objects.requireNonNull(event, "event");

        repository.saveAndFlush(
                new MeasureActivationEventEntity(event)
        );
    }

    @Override
    public List<MeasureActivationEvent> history(

            UUID measureId

    ) {

        Objects.requireNonNull(
                measureId,
                "measureId"
        );

        return repository
                .findByMeasureIdOrderByMeasureVersionAsc(
                        measureId
                )
                .stream()
                .map(entity -> Objects.requireNonNull(entity).toDomain())
                .toList();
    }
}