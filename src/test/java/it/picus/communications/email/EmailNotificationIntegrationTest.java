package it.picus.communications.email;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import it.picus.communications.api.*;
import it.picus.identity.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.catalog.api.*;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** US-COM-04: notifiche email come canale aggiuntivo, mai bloccante. */
@SpringBootTest(properties = {"PICUS_DEMO_PASSWORD=password-sintetica-email", "picus.mail.mode=file",
        "picus.mail.dispatch-delay=PT1H", "picus.mail.base-url=https://picus.example.test"})
@ActiveProfiles("demo")
@Transactional
class EmailNotificationIntegrationTest {
    @Autowired EmailPreferencesUseCases preferences;
    @Autowired EmailOutbox outbox;
    @Autowired CommunicationUseCases communications;
    @Autowired CatalogUseCases catalog;
    @Autowired ProviderOfferUseCases offers;
    @Autowired RequestUseCases requests;
    @Autowired ProposalUseCases proposals;
    @MockitoBean CurrentActorProvider actors;
    @MockitoBean EmailTransport transport;

    private void actor(AuthenticatedActor actor) { when(actors.currentActor()).thenReturn(actor); }
    private void banco() { actor(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty())); }
    private void optA() { actor(new AuthenticatedActor("opt_a", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_A))); }
    private void optB() { actor(new AuthenticatedActor("opt_b", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_B))); }

    @BeforeEach void reset() { clearInvocations(transport); }

    private String sentBody(String to) throws Exception {
        var body = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(transport, atLeastOnce()).send(eq(to), anyString(), body.capture());
        return body.getValue();
    }

    private void verified(String address) throws Exception {
        preferences.changeAddress(address);
        outbox.dispatch();
        var token = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(sentBody(address));
        assertTrue(token.find());
        assertTrue(preferences.confirm(token.group(1)));
        clearInvocations(transport);
    }

    private void publishTo(UUID organization) {
        banco();
        var group = communications.createGroup("Email " + UUID.randomUUID(), ActorRole.OPT, Set.of(organization)).id();
        var preview = communications.preview(new CommunicationModels.Selection(ActorRole.OPT, group));
        communications.send(preview, "Oggetto riservato", "Testo della comunicazione", List.of());
    }

    @Test void anAddressReceivesNothingUntilItIsVerifiedAndTheLinkWorksOnce() throws Exception {
        optB(); preferences.changeAddress("opt-b@example.test");
        assertFalse(preferences.mine().verified());
        publishTo(DemoOrganizationIds.OPT_B);
        outbox.dispatch();
        var body = sentBody("opt-b@example.test");
        verify(transport, times(1)).send(anyString(), anyString(), anyString());
        assertTrue(body.contains("https://picus.example.test/notifications/verify?token="));
        var token = body.substring(body.indexOf("token=") + 6).split("\\s")[0];
        assertTrue(preferences.confirm(token));
        assertFalse(preferences.confirm(token), "il collegamento vale una volta sola");
        assertFalse(preferences.confirm("inesistente"));
        optB(); assertTrue(preferences.mine().verified());
    }

    @Test void communicationsReachOnlyVerifiedSelectedRecipientsAndRespectPreferences() throws Exception {
        optA(); verified("opt-a@example.test");
        optB(); verified("opt-b@example.test");
        publishTo(DemoOrganizationIds.OPT_B);
        outbox.dispatch();
        var body = sentBody("opt-b@example.test");
        assertTrue(body.contains("https://picus.example.test/opt/communications/"));
        assertFalse(body.contains("Testo della comunicazione"));
        verify(transport, never()).send(eq("opt-a@example.test"), anyString(), anyString());

        optB(); preferences.changePreferences(false, true);
        clearInvocations(transport);
        publishTo(DemoOrganizationIds.OPT_B);
        outbox.dispatch();
        verifyNoInteractions(transport);
    }

    @Test void aProposalNotifiesItsRecipient() throws Exception {
        optB(); verified("opt-b@example.test");
        banco(); var measure = catalog.createMeasure(new MeasureCommand("Email " + UUID.randomUUID(), "Test", true));
        optB(); var pending = offers.submitOffer(new ProviderOfferCommand(measure.id(), Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of()));
        banco(); var offer = offers.approve(pending.id(), pending.version());
        optA(); var requestId = requests.submitRequestForMeasure(measure.id());
        banco(); requests.startProcessing(requestId);
        proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), 0,
                ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
        outbox.dispatch();
        var body = sentBody("opt-b@example.test");
        assertTrue(body.contains("https://picus.example.test/opt/proposals"));
        assertTrue(body.contains(measure.name()));
    }

    @Test void transportFailureLeavesTheCommunicationPublishedAndRetriesALimitedNumberOfTimes() throws Exception {
        optB(); verified("opt-b@example.test");
        doThrow(new IllegalStateException("SMTP non raggiungibile")).when(transport).send(anyString(), anyString(), anyString());
        publishTo(DemoOrganizationIds.OPT_B);
        assertEquals(1, communications.listSent().stream().filter(s -> s.subject().equals("Oggetto riservato")).count());
        var when = Instant.now();
        for (int attempt = 0; attempt < 8; attempt++) {
            outbox.dispatch(when);
            when = when.plus(Duration.ofDays(1));
        }
        verify(transport, times(EmailOutbox.MAX_ATTEMPTS)).send(anyString(), anyString(), anyString());
        assertEquals(1, communications.listSent().stream().filter(s -> s.subject().equals("Oggetto riservato")).count());
    }

    @Test void onlyAccountHoldersManageTheirOwnAddressAndInvalidOnesAreRejected() {
        banco(); assertThrows(AccessDeniedException.class, () -> preferences.mine());
        optA(); assertThrows(IllegalArgumentException.class, () -> preferences.changeAddress("non-un-indirizzo"));
        assertThrows(IllegalArgumentException.class, () -> preferences.changeAddress("a@b.it\r\nBcc: x@y.it"));
    }
}
