package it.picus.requests.application;

import it.picus.identity.api.AuthenticatedActor;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.requests.api.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:appointmentConcurrency;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AppointmentConcurrencyTest extends AbstractAppointmentScenario {
    private final ThreadLocal<AuthenticatedActor> actor = new ThreadLocal<>();
    @Override protected void configureActors() { when(actors.currentActor()).thenAnswer(call -> Objects.requireNonNull(actor.get())); }
    @Override protected void setActor(AuthenticatedActor value) { actor.set(value); }

    @Test void concurrentCreationForSameRequestHasOneWinnerAndOneAuditEvent() throws Exception {
        var results = race(() -> create(first, remote(10, 11)), () -> create(first, remote(10, 11)));
        assertEquals(1, results.stream().filter(Optional::isPresent).count());
        assertEquals(1, appointments.listForBanco().stream().filter(a -> a.requestId().equals(first.requestId())).count());
        assertEquals(1, proposals.getForRequest(first.requestId()).events().stream()
                .filter(event -> event.type() == RequestEventType.APPOINTMENT_CREATED).count());
    }
    @Test void differentMeasuresShareProviderCalendarAndDetectConcurrentOverlap() throws Exception {
        var second = scenario(DemoOrganizationIds.OPT_B, DemoOrganizationIds.OPT_A);
        var results = race(() -> create(first, remote(10, 12)), () -> create(second, remote(11, 13)));
        assertTrue(results.stream().allMatch(Optional::isPresent));
        assertTrue(results.stream().flatMap(Optional::stream).flatMap(result -> result.warnings().stream())
                .anyMatch(warning -> warning.code() == AppointmentWarning.Code.PROVIDER_OVERLAP));
    }
    private List<Optional<AppointmentResult>> race(Callable<AppointmentResult> firstAction, Callable<AppointmentResult> secondAction) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try {
            var a = pool.submit(task(firstAction, ready, start)); var b = pool.submit(task(secondAction, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS)); start.countDown();
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        } finally { start.countDown(); pool.shutdownNow(); }
    }
    private Callable<Optional<AppointmentResult>> task(Callable<AppointmentResult> action, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            banco(); ready.countDown();
            try {
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Avvio concorrente mancato");
                return Optional.of(action.call());
            } catch (AppointmentConflictException expected) { return Optional.empty(); }
            finally { actor.remove(); }
        };
    }
}
