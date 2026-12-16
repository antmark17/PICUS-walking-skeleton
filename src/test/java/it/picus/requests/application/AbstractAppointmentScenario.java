package it.picus.requests.application;

import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.territory.application.DemoTerritorySeed;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.when;

abstract class AbstractAppointmentScenario {
    @Autowired it.picus.identity.infrastructure.persistence.OptAccountService optAccounts;
    @Autowired protected CatalogUseCases catalog;
    @Autowired protected ProviderOfferUseCases offers;
    @Autowired protected RequestUseCases requests;
    @Autowired protected ProposalUseCases proposals;
    @Autowired protected AppointmentUseCases appointments;
    @MockitoBean protected CurrentActorProvider actors;
    protected final LocalDate day = LocalDate.now(ZoneId.of("Europe/Rome")).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
    protected Scenario first;
    @BeforeEach void prepareAppointmentScenario() { configureActors(); first = scenario(DemoOrganizationIds.OPT_B, DemoOrganizationIds.OPT_A); }
    protected void configureActors() {}
    protected void setActor(AuthenticatedActor actor) { when(actors.currentActor()).thenReturn(actor); }
    protected void banco() { setActor(bancoIdentity()); }
    protected void optA() { opt(DemoOrganizationIds.OPT_A); }
    protected void optB() { opt(DemoOrganizationIds.OPT_B); }
    protected void opt(UUID id) { setActor(new AuthenticatedActor("opt-" + id, ActorRole.OPT, Optional.of(id))); }
    protected AuthenticatedActor bancoIdentity() { return new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()); }
    protected AuthenticatedActor optBIdentity() { return new AuthenticatedActor("opt_b", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_B)); }
    protected Scenario scenario(UUID provider, UUID requester) {
        TestProviderAccounts.forOpts(optAccounts, provider);
        banco(); var measure = catalog.createMeasure(new MeasureCommand("Appuntamenti " + UUID.randomUUID(), "Misura sintetica per i test", true));
        opt(provider); var pending = offers.submitOffer(new ProviderOfferCommand(measure.id(), Set.of(DeliveryMode.REMOTE, DeliveryMode.IN_PERSON), "Sede demo",
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of()));
        banco(); var offer = offers.approve(pending.id(), pending.version());
        opt(requester); UUID requestId = requests.submitRequestForMeasure(measure.id());
        banco(); requests.startProcessing(requestId);
        var proposal = proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), 0, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
        opt(provider); var assignment = proposals.accept(proposal.id(), proposal.version());
        banco(); return new Scenario(requestId, measure.id(), offer, assignment);
    }
    protected AppointmentResult create(Scenario scenario, AppointmentDetails details) {
        return appointments.create(scenario.requestId(), new CreateAppointmentCommand(scenario.assignment().id(), details));
    }
    protected AppointmentDetails remote(int start, Integer end) {
        return new AppointmentDetails(day, LocalTime.of(start, 0), end == null ? null : LocalTime.of(end, 0), DeliveryMode.REMOTE,
                null, null, null, null, "https://video.example.test/meeting");
    }
    protected AppointmentDetails inPerson(int start, int end) {
        return new AppointmentDetails(day, LocalTime.of(start, 0), LocalTime.of(end, 0), DeliveryMode.IN_PERSON,
                DemoTerritorySeed.NEIGHBOR, "Sede dimostrativa", "Referente professionale demo", "+39 000 000 0000", null);
    }
    protected record Scenario(UUID requestId, UUID measureId, ProviderOfferView offer, ProposalView assignment) {}
}
