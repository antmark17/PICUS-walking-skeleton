package it.picus.catalog.application;

import it.picus.catalog.api.MeasureValidityLookup;
import it.picus.catalog.domain.MeasureActivationEvent;
import it.picus.catalog.domain.MeasureActivationHistoryRepository;

import java.time.Clock;
import java.time.Instant;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ricostruisce la validita temporale delle misure
 * utilizzando esclusivamente gli eventi persistiti.
 *
 * Non deduce la validita passata dallo stato
 * corrente del catalogo.
 */
@Service
@Transactional(readOnly = true)
public class MeasureValidityService
        implements MeasureValidityLookup {

    private final MeasureActivationHistoryRepository
            activationHistory;

    private final Clock clock;

    public MeasureValidityService(

            MeasureActivationHistoryRepository
                    activationHistory,

            @Qualifier("catalogClock") Clock clock

    ) {

        this.activationHistory = activationHistory;

        this.clock = clock;
    }

    @Override
    public boolean wasActiveDuring(

            UUID measureId,

            Instant fromInclusive,

            Instant toExclusive

    ) {

        Objects.requireNonNull(
                measureId,
                "measureId"
        );

        Objects.requireNonNull(
                fromInclusive,
                "fromInclusive"
        );

        Objects.requireNonNull(
                toExclusive,
                "toExclusive"
        );

        if (!fromInclusive.isBefore(toExclusive)) {

            throw new IllegalArgumentException(
                    "Intervallo temporale non valido"
            );
        }

        // Non attribuire validita a intervalli futuri.

        Instant now = clock.instant();

        Instant effectiveEnd =
                earlier(toExclusive, now);

        if (!fromInclusive.isBefore(effectiveEnd)) {

            return false;
        }

        List<MeasureActivationEvent> history =
                activationHistory.history(measureId);

        if (history.isEmpty()) {

            return false;
        }

        // Verifica della coerenza dello storico.

        for (int i = 0; i < history.size(); i++) {

            MeasureActivationEvent current =
                    history.get(i);

            if (!measureId.equals(current.measureId())) {

                throw new IllegalStateException(
                        "Evento associato a una misura diversa"
                );
            }

            if (i > 0) {

                MeasureActivationEvent previous =
                        history.get(i - 1);

                if (current.measureVersion()
                            <= previous.measureVersion()

                        || current.observedAt()
                            .isBefore(previous.observedAt())) {

                    throw new IllegalStateException(
                            "Storico misura non coerente"
                    );
                }
            }
        }

        // Ricostruzione degli intervalli di attivazione.

        for (int i = 0; i < history.size(); i++) {

            MeasureActivationEvent event =
                    history.get(i);

            if (!event.active()) {

                continue;
            }

            Instant activeFrom =
                    event.observedAt();

            Instant activeUntil =
                    i + 1 < history.size()

                            ? history.get(i + 1)
                                .observedAt()

                            : effectiveEnd;

            Instant overlapStart =
                    later(
                            activeFrom,
                            fromInclusive
                    );

            Instant overlapEnd =
                    earlier(
                            activeUntil,
                            effectiveEnd
                    );

            // Deve esistere una sovrapposizione
            // temporale di durata positiva.

            if (overlapStart.isBefore(overlapEnd)) {

                return true;
            }
        }

        return false;
    }

    private static Instant earlier(
            Instant first,
            Instant second
    ) {

        return first.isBefore(second)
                ? first
                : second;
    }

    private static Instant later(
            Instant first,
            Instant second
    ) {

        return first.isAfter(second)
                ? first
                : second;
    }
}