package it.picus.catalog.infrastructure;

import it.picus.catalog.domain.Measure;
import it.picus.catalog.domain.MeasureActivationEvent;
import it.picus.catalog.domain.MeasureActivationHistoryRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inizializza lo storico delle misure preesistenti.
 *
 * Registra esclusivamente lo stato osservato
 * al momento dell'inizializzazione.
 *
 * Non ricostruisce informazioni storiche
 * non disponibili.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class MeasureActivationHistoryInitializer
        implements ApplicationRunner {

    private final SpringDataMeasureRepository measures;

    private final MeasureActivationHistoryRepository
            activationHistory;

    private final Clock clock;

    public MeasureActivationHistoryInitializer(

            SpringDataMeasureRepository measures,

            MeasureActivationHistoryRepository
                    activationHistory,

            @Qualifier("catalogClock") Clock clock

    ) {

        this.measures = measures;

        this.activationHistory = activationHistory;

        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {

        for (MeasureEntity entity :
                measures.findAllForActivationObservation()) {

            Measure measure = entity.toDomain();

            if (!activationHistory
                    .history(measure.id())
                    .isEmpty()) {

                continue;
            }

            Instant observedAt = clock.instant()
                    .truncatedTo(ChronoUnit.MICROS);

            activationHistory.append(

                    MeasureActivationEvent.recordState(

                            measure.id(),

                            measure.version(),

                            measure.active(),

                            observedAt
                    )
            );
        }
    }
}