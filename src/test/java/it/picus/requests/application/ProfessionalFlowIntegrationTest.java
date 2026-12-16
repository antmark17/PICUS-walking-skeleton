package it.picus.requests.application;

import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.matching.api.*;
import it.picus.operators.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.territory.application.DemoTerritorySeed;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class ProfessionalFlowIntegrationTest {
    @Autowired CatalogUseCases catalog;
    @Autowired ProfessionalOfferUseCases professionalOffers;
    @Autowired MatchingUseCases matching;
    @Autowired RequestUseCases requests;
    @Autowired ProposalUseCases proposals;
    @Autowired AppointmentUseCases appointments;
    @MockitoBean CurrentActorProvider actors;
    @MockitoBean OperatorDirectory operators;
    private final UUID operatorId = UUID.randomUUID();

    @Autowired it.picus.identity.infrastructure.persistence.OperatorAccountService operatorAccounts;

    @BeforeEach void operatorDirectory() {
        when(operators.findById(operatorId)).thenReturn(Optional.of(new OperatorSummary(operatorId, "Anna", "Verdi",
                OperatorType.ESTERNO_BANCO, "anna@example.test", null, true, Optional.empty(), true)));
        TestProviderAccounts.forOperator(operatorAccounts, operatorId);
    }

    @Test void localProfessionalCompletesProposalConfirmationAndPublicationFlow() {
        banco();
        var measure = catalog.createMeasure(new MeasureCommand("Misura professionista " + UUID.randomUUID(), "Test", true));
        operator();
        var pending = professionalOffers.submitMine(new ProfessionalOfferCommand(measure.id(), DemoTerritorySeed.CENTRE,
                Set.of(DeliveryMode.REMOTE, DeliveryMode.IN_PERSON), "Studio professionale",
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of()));
        banco(); var offer = professionalOffers.approve(pending.id(), pending.version());
        opt(); UUID requestId = requests.submitRequestForMeasure(measure.id());
        banco(); requests.startProcessing(requestId);
        var candidates = matching.findCandidates(requestId);
        var candidate = candidates.candidates().stream().filter(c -> c.provider().equals(
                new ProviderKey(ProviderKind.PROGRAM_OPERATOR, operatorId))).findFirst().orElseThrow();
        assertEquals(RankingTier.LOCAL_PROGRAM_OPERATOR, candidate.tier());
        var proposal = proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), 0,
                ProposalSelectionReason.FOLLOW_RECOMMENDATION, false));
        operator(); var assignment = proposals.accept(proposal.id(), proposal.version());
        banco();
        LocalDate day = LocalDate.now(ZoneId.of("Europe/Rome")).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        var created = appointments.create(requestId, new CreateAppointmentCommand(assignment.id(),
                new AppointmentDetails(day, LocalTime.of(10, 0), LocalTime.of(11, 0), DeliveryMode.REMOTE,
                        null, null, null, null, "https://video.example.test/operator"))).appointment();
        assertEquals(new ProviderKey(ProviderKind.PROGRAM_OPERATOR, operatorId), created.provider());
        operator(); var confirmed = appointments.confirm(created.id(), created.version());
        banco(); var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        assertEquals(AppointmentStatus.PUBLISHED, published.status());
        opt(); assertEquals(published.id(), appointments.getPublished(published.id()).id());
    }

    private void banco() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty())); }
    private void opt() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt-a", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_A))); }
    private void operator() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("operator", ActorRole.OPERATORE,
            Optional.empty(), Optional.of(operatorId))); }
}
