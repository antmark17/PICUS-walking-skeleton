package it.picus.requests.application;

import it.picus.identity.api.AuthenticatedActor;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:lifecycleConcurrency;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RequestLifecycleConcurrencyTest extends AbstractLifecycleScenario {
    private final ThreadLocal<AuthenticatedActor> actor = new ThreadLocal<>();
    @Override protected void configureActors() { when(actors.currentActor()).thenAnswer(call -> Objects.requireNonNull(actor.get())); }
    @Override protected void setActor(AuthenticatedActor value) { actor.set(value); }
    @Test void simultaneousCompletionAndDefinitiveCancellationHaveExactlyOneWinner() throws Exception {
        var published = published(); var expected = expected(); afterAppointment();
        var winners = race(() -> lifecycle.confirmPerformed(published.id(), published.version(), true), bancoIdentity(),
                () -> lifecycle.cancelRequest(first.requestId(), expected, LifecycleReason.OPT_WITHDRAWAL), bancoIdentity());
        assertEquals(1, winners.stream().filter(Boolean::booleanValue).count());
        var request = requests.getForBanco(first.requestId());
        var appointment = appointments.getForBanco(published.id()).appointment();
        assertTrue(request.status() == RequestStatus.COMPLETATA || request.status() == RequestStatus.ANNULLATA);
        assertEquals(request.status() == RequestStatus.COMPLETATA ? AppointmentStatus.PERFORMED : AppointmentStatus.CANCELLED, appointment.status());
        assertEquals(ProposalStatus.CLOSED, proposals.getProposal(first.assignment().id()).status());
        assertEquals(1, proposals.getForRequest(first.requestId()).events().stream().filter(e -> e.type() == RequestEventType.REQUEST_COMPLETED || e.type() == RequestEventType.REQUEST_CANCELLED).count());
    }
    @Test void concurrentSignalAndCompletionCannotLeaveCompletedRequestWithOpenSignal() throws Exception {
        var published = published(); afterAppointment();
        var winners = race(() -> lifecycle.confirmPerformed(published.id(), published.version(), true), bancoIdentity(),
                () -> appointments.signalChange(published.id(), published.version(), AppointmentChangeType.CANCEL, AppointmentChangeReason.SCHEDULE_ISSUE), optBIdentity());
        assertEquals(1, winners.stream().filter(Boolean::booleanValue).count());
        var current = lifecycle.getForBanco(first.requestId());
        if (current.request().status() == RequestStatus.COMPLETATA) {
            assertTrue(current.openChanges().isEmpty());
            assertEquals(AppointmentStatus.PERFORMED, appointments.getForBanco(published.id()).appointment().status());
        } else {
            assertEquals(RequestStatus.IN_ELABORAZIONE, current.request().status());
            assertEquals(1, current.openChanges().size());
            assertEquals(AppointmentStatus.PUBLISHED, appointments.getForBanco(published.id()).appointment().status());
        }
    }
    private List<Boolean> race(Callable<?> firstAction, AuthenticatedActor firstActor, Callable<?> secondAction, AuthenticatedActor secondActor) throws Exception {
        var pool = Executors.newFixedThreadPool(2); var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try {
            var a = pool.submit(task(firstAction, firstActor, ready, start)); var b = pool.submit(task(secondAction, secondActor, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS)); start.countDown();
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        } finally { start.countDown(); pool.shutdownNow(); }
    }
    private Callable<Boolean> task(Callable<?> action, AuthenticatedActor current, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            actor.set(current); ready.countDown();
            try {
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Avvio concorrente mancato");
                action.call(); return true;
            } catch (LifecycleConflictException | AppointmentConflictException expected) { return false; }
            finally { actor.remove(); }
        };
    }
}
