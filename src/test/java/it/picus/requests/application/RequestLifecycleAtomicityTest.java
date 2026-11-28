package it.picus.requests.application;

import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.requests.domain.RequestEvent;
import it.picus.requests.infrastructure.JpaRequestEventRepositoryAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:lifecycleAtomicity;DB_CLOSE_DELAY=-1")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RequestLifecycleAtomicityTest extends AbstractLifecycleScenario {
    @MockitoSpyBean JpaRequestEventRepositoryAdapter events;
    @Test void failureOnLastCompletionEventRollsBackAllThreeStatesAndVerificationMetadata() {
        var published = published(); afterAppointment();
        int count = proposals.getForRequest(first.requestId()).events().size();
        failOn(RequestEventType.REQUEST_COMPLETED);
        assertThrows(DataAccessResourceFailureException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), true));
        assertUnchanged(published, count);
        assertTrue(appointments.getForBanco(published.id()).appointment().closure().isEmpty());
    }
    @Test void definitiveCancellationFailureRestoresAssignmentAppointmentAndOpenSignal() {
        var published = published(); var change = signal(published);
        var expected = expected(); int count = proposals.getForRequest(first.requestId()).events().size();
        failOn(RequestEventType.REQUEST_CANCELLED);
        assertThrows(DataAccessResourceFailureException.class, () -> lifecycle.cancelRequest(first.requestId(), expected, LifecycleReason.OPT_WITHDRAWAL));
        assertUnchanged(published, count);
        assertEquals(AppointmentChangeStatus.OPEN, appointments.listChangesForBanco(published.id()).getFirst().status());
        assertEquals(change.version(), appointments.listChangesForBanco(published.id()).getFirst().version());
    }
    @Test void replacementFailureDoesNotReleaseAssignmentOrLoseSignals() {
        var published = published(); signal(published);
        var expected = expected(); int count = proposals.getForRequest(first.requestId()).events().size();
        failOn(RequestEventType.SEARCH_REOPENED);
        assertThrows(DataAccessResourceFailureException.class, () -> lifecycle.replaceProvider(first.requestId(), expected, LifecycleReason.PROVIDER_UNAVAILABLE));
        assertUnchanged(published, count);
        assertEquals(AppointmentChangeStatus.OPEN, appointments.listChangesForBanco(published.id()).getFirst().status());
    }
    @Test void appointmentOnlyCancellationRollsBackWhenSignalDecisionCannotBeAudited() {
        var published = published(); signal(published);
        int count = proposals.getForRequest(first.requestId()).events().size(); failOn(RequestEventType.APPOINTMENT_CHANGE_RESOLVED);
        assertThrows(DataAccessResourceFailureException.class, () -> lifecycle.cancelAppointment(published.id(), published.version(), LifecycleReason.SCHEDULE_REPLAN));
        assertUnchanged(published, count);
        assertEquals(AppointmentChangeStatus.OPEN, appointments.listChangesForBanco(published.id()).getFirst().status());
    }
    private AppointmentChangeView signal(AppointmentView published) {
        optB(); var change = appointments.signalChange(published.id(), published.version(), AppointmentChangeType.CANCEL, AppointmentChangeReason.SCHEDULE_ISSUE);
        banco(); return change;
    }
    private void assertUnchanged(AppointmentView published, int count) {
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(first.requestId()).status());
        assertEquals(ProposalStatus.ACCEPTED, proposals.getProposal(first.assignment().id()).status());
        assertEquals(AppointmentStatus.PUBLISHED, appointments.getForBanco(published.id()).appointment().status());
        assertEquals(published.version(), appointments.getForBanco(published.id()).appointment().version());
        assertEquals(count, proposals.getForRequest(first.requestId()).events().size());
    }
    private void failOn(RequestEventType type) {
        JpaRequestEventRepositoryAdapter target = AopTestUtils.getUltimateTargetObject(events);
        doAnswer(call -> {
            RequestEvent event = call.getArgument(0);
            if (event.type() == type) throw new DataAccessResourceFailureException("Errore audit simulato nel test");
            return call.callRealMethod();
        }).when(target).append(any());
    }
}
