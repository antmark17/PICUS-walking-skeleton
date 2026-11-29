package it.picus.catalog.application;

import it.picus.catalog.domain.MeasureActivationEvent;
import it.picus.catalog.domain.MeasureActivationHistoryRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MeasureValidityServiceTest {

    private final UUID measureId =
            UUID.randomUUID();

    private final MeasureActivationHistoryRepository history =
            mock(MeasureActivationHistoryRepository.class);

    private final Clock clock =
            Clock.fixed(
                    Instant.parse("2027-01-01T00:00:00Z"),
                    ZoneOffset.UTC
            );

    private final MeasureValidityService service =
            new MeasureValidityService(
                    history,
                    clock
            );

    // TEST 1 - Storico assente

    @Test
    void rejectsUnknownHistory() {

        when(history.history(measureId))
                .thenReturn(List.of());

        assertFalse(
                activeDuring(
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );
    }

    // TEST 2 - Disattivazione successiva

    @Test
    void preservesHistoricalValidityAfterDeactivation() {

        events(
                event(0, true, "2026-07-10T00:00:00Z"),
                event(1, false, "2026-10-01T00:00:00Z")
        );

        assertTrue(
                activeDuring(
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );

        assertFalse(
                activeDuring(
                        "2026-10-01T00:00:00Z",
                        "2027-01-01T00:00:00Z"
                )
        );
    }

    // TEST 3 - Riattivazione

    @Test
    void supportsReactivation() {

        events(
                event(0, true, "2026-07-10T00:00:00Z"),
                event(1, false, "2026-10-01T00:00:00Z"),
                event(2, true, "2026-11-20T00:00:00Z")
        );

        assertFalse(
                activeDuring(
                        "2026-10-01T00:00:00Z",
                        "2026-11-20T00:00:00Z"
                )
        );

        assertTrue(
                activeDuring(
                        "2026-10-01T00:00:00Z",
                        "2027-01-01T00:00:00Z"
                )
        );
    }

    // TEST 4 - Nessuna validita retroattiva

    @Test
    void doesNotInventValidityBeforeFirstObservation() {

        events(
                event(5, true, "2026-11-29T00:00:00Z")
        );

        assertFalse(
                activeDuring(
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );

        assertTrue(
                activeDuring(
                        "2026-10-01T00:00:00Z",
                        "2027-01-01T00:00:00Z"
                )
        );
    }

    // TEST 5 - Estremo finale escluso

    @Test
    void activationAtExclusiveEndDoesNotCount() {

        events(
                event(0, true, "2026-10-01T00:00:00Z")
        );

        assertFalse(
                activeDuring(
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );
    }

    // TEST 6 - Periodo futuro

    @Test
    void rejectsFutureValidity() {

        events(
                event(0, true, "2026-07-01T00:00:00Z")
        );

        assertFalse(
                activeDuring(
                        "2027-01-01T00:00:00Z",
                        "2027-04-01T00:00:00Z"
                )
        );
    }

    // TEST 7 - Intervallo non valido

    @Test
    void rejectsInvalidInterval() {

        assertThrows(
                IllegalArgumentException.class,
                () -> activeDuring(
                        "2026-10-01T00:00:00Z",
                        "2026-07-01T00:00:00Z"
                )
        );
    }

    // TEST 8 - Intervallo di durata nulla

    @Test
    void rejectsZeroDurationActivation() {

        events(
                event(0, true, "2026-08-01T00:00:00Z"),
                event(1, false, "2026-08-01T00:00:00Z")
        );

        assertFalse(
                activeDuring(
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );
    }

    // TEST 9 - Storico incoerente

    @Test
    void rejectsInconsistentHistory() {

        events(
                event(0, true, "2026-08-01T00:00:00Z"),
                event(1, false, "2026-07-01T00:00:00Z")
        );

        assertThrows(
                IllegalStateException.class,
                () -> activeDuring(
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );
    }

    // METODI DI SUPPORTO

    private boolean activeDuring(
            String from,
            String to
    ) {

        return service.wasActiveDuring(

                measureId,

                Instant.parse(from),

                Instant.parse(to)
        );
    }

    private void events(
            MeasureActivationEvent... events
    ) {

        when(history.history(measureId))
                .thenReturn(List.of(events));
    }

    private MeasureActivationEvent event(

            long version,

            boolean active,

            String observedAt

    ) {

        return MeasureActivationEvent.recordState(

                measureId,

                version,

                active,

                Instant.parse(observedAt)
        );
    }
}