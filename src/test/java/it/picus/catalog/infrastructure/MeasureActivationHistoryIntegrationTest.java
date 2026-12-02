package it.picus.catalog.infrastructure;

import it.picus.catalog.api.MeasureValidityLookup;
import it.picus.catalog.domain.Measure;
import it.picus.catalog.domain.MeasureActivationEvent;
import it.picus.catalog.domain.MeasureActivationHistoryRepository;
import it.picus.catalog.domain.MeasureRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class MeasureActivationHistoryIntegrationTest {

    @Autowired
    private MeasureRepository measures;

    @Autowired
    private MeasureActivationHistoryRepository history;

    @Autowired
    private SpringDataMeasureRepository springData;

    @Autowired
    private MeasureActivationHistoryInitializer initializer;

    @Autowired
    private MeasureValidityLookup validity;

    @TestBean(
            name = "catalogClock",
            methodName = "createClock"
    )
    private Clock catalogClock;

    static Clock createClock() {

        return new MutableClock(

                new AtomicReference<>(
                        Instant.parse(
                                "2026-06-01T00:00:00Z"
                        )
                ),

                ZoneOffset.UTC
        );
    }

    @BeforeEach
    void setUp() {

        setTime("2026-07-01T00:00:00Z");
    }

    // =============================================
    // TEST 1 - STORICO REALE DELLE VARIAZIONI
    // =============================================

    @Test
    void persistsActivationDeactivationAndReactivation() {

        Measure created = measures.save(

                Measure.create(
                        "Misura " + UUID.randomUUID(),
                        "Descrizione di test",
                        true
                )
        );

        UUID id = created.id();

        assertEquals(
                1,
                history.history(id).size()
        );

        // La modifica descrittiva non deve
        // creare un evento di attivazione.

        setTime("2026-08-01T00:00:00Z");

        Measure renamed = measures.save(

                created.withDetails(
                        created.name(),
                        "Descrizione aggiornata",
                        true
                )
        );

        assertEquals(
                1,
                history.history(id).size()
        );

        // Disattivazione nel Q4.

        setTime("2026-10-01T00:00:00Z");

        Measure inactive = measures.save(
                renamed.withActive(false)
        );

        assertEquals(
                2,
                history.history(id).size()
        );

        assertFalse(
                measures.findById(id)
                        .orElseThrow()
                        .active()
        );

        setTime("2026-11-01T00:00:00Z");

        assertTrue(
                activeDuring(
                        id,
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );

        assertFalse(
                activeDuring(
                        id,
                        "2026-10-01T00:00:00Z",
                        "2027-01-01T00:00:00Z"
                )
        );

        // Riattivazione nel Q4.

        setTime("2026-11-20T00:00:00Z");

        measures.save(
                inactive.withActive(true)
        );

        setTime("2026-12-01T00:00:00Z");

        List<MeasureActivationEvent> events =
                history.history(id);

        assertEquals(3, events.size());

        assertEquals(

                List.of(true, false, true),

                events.stream()
                        .map(MeasureActivationEvent::active)
                        .toList()
        );

        assertEquals(

                List.of(
                        Instant.parse(
                                "2026-07-01T00:00:00Z"
                        ),
                        Instant.parse(
                                "2026-10-01T00:00:00Z"
                        ),
                        Instant.parse(
                                "2026-11-20T00:00:00Z"
                        )
                ),

                events.stream()
                        .map(MeasureActivationEvent::observedAt)
                        .toList()
        );

        assertTrue(
                activeDuring(
                        id,
                        "2026-10-01T00:00:00Z",
                        "2027-01-01T00:00:00Z"
                )
        );
    }

    // =============================================
    // TEST 2 - MISURE PREESISTENTI E IDEMPOTENZA
    // =============================================

    @Test
    void initializesLegacyMeasureWithoutInventingHistory() {

        Measure legacy = Measure.create(
                "Misura legacy " + UUID.randomUUID(),
                "Misura precedente allo storico",
                true
        );

        // Inserimento diretto per simulare una misura
        // esistente prima dell'introduzione dello storico.

        springData.saveAndFlush(
                MeasureEntity.from(legacy)
        );

        UUID id = legacy.id();

        assertTrue(
                history.history(id).isEmpty()
        );

        setTime("2026-11-29T10:00:00Z");

        initializer.run(null);

        List<MeasureActivationEvent> first =
                history.history(id);

        assertEquals(1, first.size());

        assertTrue(
                first.getFirst().active()
        );

        assertEquals(

                Instant.parse(
                        "2026-11-29T10:00:00Z"
                ),

                first.getFirst().observedAt()
        );

        // Una seconda inizializzazione non deve
        // modificare o duplicare lo storico.

        setTime("2026-11-30T10:00:00Z");

        initializer.run(null);

        assertEquals(
                first,
                history.history(id)
        );

        // Il Q3 non puo essere ricostruito.

        assertFalse(
                activeDuring(
                        id,
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );

        // Il Q4 contiene la prima osservazione.

        assertTrue(
                activeDuring(
                        id,
                        "2026-10-01T00:00:00Z",
                        "2027-01-01T00:00:00Z"
                )
        );
    }

    // =============================================
    // TEST 3 - ROLLBACK DELLA TRANSAZIONE
    // =============================================

    @Test
    void rollsBackMeasureAndHistoryTogether() {

        Measure created = measures.save(

                Measure.create(
                        "Rollback " + UUID.randomUUID(),
                        "Descrizione di test",
                        true
                )
        );

        UUID id = created.id();

        assertTrue(
                measures.findById(id).isPresent()
        );

        assertEquals(
                1,
                history.history(id).size()
        );

        TestTransaction.flagForRollback();

        TestTransaction.end();

        assertTrue(
                measures.findById(id).isEmpty()
        );

        assertTrue(
                history.history(id).isEmpty()
        );
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private boolean activeDuring(
            UUID measureId,
            String from,
            String to
    ) {

        return validity.wasActiveDuring(

                measureId,

                Instant.parse(from),

                Instant.parse(to)
        );
    }

    private void setTime(String instant) {

        ((MutableClock) catalogClock)
                .setInstant(
                        Instant.parse(instant)
                );
    }

    // Clock controllabile esclusivamente nei test.

    private static final class MutableClock
            extends Clock {

        private final AtomicReference<Instant> current;

        private final ZoneId zone;

        private MutableClock(

                AtomicReference<Instant> current,

                ZoneId zone

        ) {

            this.current = current;

            this.zone = zone;
        }

        void setInstant(Instant instant) {

            current.set(instant);
        }

        @Override
        public Instant instant() {

            return current.get();
        }

        @Override
        public ZoneId getZone() {

            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {

            return new MutableClock(
                    current,
                    zone
            );
        }
    }
}