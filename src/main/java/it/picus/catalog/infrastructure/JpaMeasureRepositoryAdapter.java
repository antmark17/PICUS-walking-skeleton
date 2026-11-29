package it.picus.catalog.infrastructure;

import it.picus.catalog.domain.Measure;
import it.picus.catalog.domain.MeasureRepository;
import it.picus.catalog.domain.MeasureActivationEvent;
import it.picus.catalog.domain.MeasureActivationHistoryRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
public class JpaMeasureRepositoryAdapter
        implements MeasureRepository {

    private final SpringDataMeasureRepository repository;

    private final MeasureActivationHistoryRepository
            activationHistory;

    private final Clock clock;

    public JpaMeasureRepositoryAdapter(

            SpringDataMeasureRepository repository,

            MeasureActivationHistoryRepository
                    activationHistory,

            @Qualifier("catalogClock") Clock clock

    ) {

        this.repository = repository;

        this.activationHistory = activationHistory;

        this.clock = clock;
    }

    // =============================================
    // SALVATAGGIO ATOMICO MISURA E STORICO
    // =============================================

    @Override
    @Transactional
    public Measure save(Measure measure) {

        Measure saved = repository
                .saveAndFlush(MeasureEntity.from(measure))
                .toDomain();

        registerActivationState(saved);

        return saved;
    }

    // =============================================
    // REGISTRAZIONE STATO DI ATTIVAZIONE
    // =============================================

    private void registerActivationState(Measure measure) {

        List<MeasureActivationEvent> history =
                activationHistory.history(measure.id());

        long version = measure.version();

        Instant observedAt = clock.instant()
                .truncatedTo(ChronoUnit.MICROS);

        if (!history.isEmpty()) {

            MeasureActivationEvent last =
                    history.getLast();

            if (version < last.measureVersion()) {

                throw new IllegalStateException(
                        "Versione misura incoerente con lo storico"
                );
            }

            // Nessuna variazione dello stato.

            if (last.active() == measure.active()) {

                return;
            }

            if (version == last.measureVersion()) {

                throw new IllegalStateException(
                        "Stato misura incoerente con la versione"
                );
            }

            if (observedAt.isBefore(last.observedAt())) {

                throw new IllegalStateException(
                        "Data evento precedente allo storico"
                );
            }
        }

        activationHistory.append(

                MeasureActivationEvent.recordState(

                        measure.id(),

                        version,

                        measure.active(),

                        observedAt
                )
        );
    }

    // =============================================
    // RICERCA PER ID
    // =============================================

    @Override
    public Optional<Measure> findById(UUID id) {

        return repository
                .findById(id)
                .map(MeasureEntity::toDomain);
    }

    // =============================================
    // RICERCA PER NOME
    // =============================================

    @Override
    public Optional<Measure> findByNameKey(
            String nameKey
    ) {

        return repository
                .findByNameKey(nameKey)
                .map(MeasureEntity::toDomain);
    }

    // =============================================
    // CONSULTAZIONE COMPLETA
    // =============================================

    @Override
    public List<Measure> findAll() {

        return repository
                .findAllByOrderByNameKeyAscIdAsc()
                .stream()
                .map(MeasureEntity::toDomain)
                .toList();
    }

    // =============================================
    // CONSULTAZIONE MISURE ATTIVE
    // =============================================

    @Override
    public List<Measure> findActive() {

        return repository
                .findByActiveTrueOrderByNameKeyAscIdAsc()
                .stream()
                .map(MeasureEntity::toDomain)
                .toList();
    }
}