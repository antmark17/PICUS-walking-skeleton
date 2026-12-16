package it.picus.integration;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.communications.api.CommunicationModels.AttachmentUpload;
import it.picus.communications.api.CommunicationModels.Selection;
import it.picus.communications.api.CommunicationUseCases;
import it.picus.identity.application.OptAccountManagementService;
import it.picus.matching.api.MatchingUseCases;
import it.picus.matching.api.ProviderCandidateDto;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.operators.application.OperatorManagementService;
import it.picus.providers.api.DeliveryMode;
import it.picus.providers.api.ProfessionalOfferCommand;
import it.picus.providers.api.ProfessionalOfferUseCases;
import it.picus.matching.api.ProviderKind;
import it.picus.providers.api.ProviderOfferStatus;
import it.picus.providers.api.ProviderOfferUseCases;
import it.picus.providers.api.ProviderOfferView;
import it.picus.providers.api.WeeklyAvailability;
import it.picus.requests.api.*;
import it.picus.identity.api.ActorRole;
import it.picus.territory.domain.TerritoryRepository;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

/**
 * Academic walkthrough: requests in every relevant state, proposals, appointments and two communications, created only
 * through the public use cases (same rules and permissions as the interface). Runs once, after the simulated offers.
 */
@Component
@Profile("academic")
@ConditionalOnProperty(name = "picus.academic.walkthrough", havingValue = "true")
public class AcademicScenario {
    private static final Logger LOG = LoggerFactory.getLogger(AcademicScenario.class);
    static final String GROUP_OPT = "OPT di Salerno";
    static final String GROUP_OPERATORS = "Operatori sul territorio";
    private static final String REQUESTER = "opt_demo_01", SECOND_REQUESTER = "opt_demo_02";

    private final RequestUseCases requests;
    private final RequestReadUseCases reads;
    private final ProposalUseCases proposals;
    private final AppointmentUseCases appointments;
    private final RequestLifecycleUseCases lifecycle;
    private final MatchingUseCases matching;
    private final ProviderOfferUseCases offers;
    private final ProfessionalOfferUseCases professionals;
    private final OptAccountManagementService accounts;
    private final TerritoryRepository territories;
    private final CommunicationUseCases communications;
    private final UserDetailsService users;
    private final OperatorManagementService operators;

    public AcademicScenario(RequestUseCases requests, RequestReadUseCases reads, ProposalUseCases proposals,
            AppointmentUseCases appointments, RequestLifecycleUseCases lifecycle, MatchingUseCases matching,
            ProviderOfferUseCases offers, ProfessionalOfferUseCases professionals, OptAccountManagementService accounts,
            TerritoryRepository territories, CommunicationUseCases communications, UserDetailsService users,
            OperatorManagementService operators) {
        this.operators = operators;
        this.requests = requests; this.reads = reads; this.proposals = proposals; this.appointments = appointments;
        this.lifecycle = lifecycle; this.matching = matching; this.offers = offers; this.professionals = professionals;
        this.accounts = accounts; this.territories = territories; this.communications = communications; this.users = users;
    }

    @Order(4)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            if (prepare()) LOG.info("AMBIENTE ACCADEMICO: scenari di richieste, appuntamenti e comunicazioni preparati");
        } catch (RuntimeException e) {
            LOG.warn("AMBIENTE ACCADEMICO: scenari non completati ({}: {})", e.getClass().getSimpleName(), e.getMessage());
        }
    }

    /** False when already prepared. */
    public boolean prepare() {
        var previous = SecurityContextHolder.getContext();
        try {
            as("banco");
            if (communications.groups().stream().anyMatch(g -> g.name().equals(GROUP_OPT))) return false;
            sendCommunications();
            describe(DemoOperatorIds.INTERNAL, "065116", Set.of(DemoCatalogSeed.FOOD_EDUCATION, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT));
            describe(DemoOperatorIds.EXTERNAL, "065037", Set.of(DemoCatalogSeed.FOOD_EDUCATION));

            // 1. Candidates ready to be compared: the programme operator of the town against a busier neighbouring OPT.
            processing(REQUESTER, DemoCatalogSeed.FOOD_EDUCATION);
            // 2. Just submitted.
            submit(REQUESTER, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT);
            // 3. Proposal waiting for a provider OPT.
            propose(processing(REQUESTER, DemoCatalogSeed.SCHOOL_SUPPORT), c -> c.provider().kind() == ProviderKind.OPT);
            // 4. Proposal waiting for the internal programme operator.
            propose(processing(SECOND_REQUESTER, DemoCatalogSeed.FOOD_EDUCATION),
                    c -> c.provider().id().equals(DemoOperatorIds.INTERNAL));
            // 5. Accepted, appointment still to be scheduled.
            accept(propose(processing(SECOND_REQUESTER, DemoCatalogSeed.SCHOOL_SUPPORT), c -> true));
            // 6. Published appointment with the external programme operator.
            appointment(processing(REQUESTER, DemoCatalogSeed.FOOD_EDUCATION),
                    c -> c.provider().id().equals(DemoOperatorIds.EXTERNAL), workingDay(3), false);
            // 7. Completed request.
            appointment(processing(SECOND_REQUESTER, DemoCatalogSeed.SCHOOL_SUPPORT),
                    c -> c.provider().kind() == ProviderKind.OPT, workingDay(-4), true);
            // 8. A refusal: the request stays open for the next candidate.
            var declined = propose(processing(SECOND_REQUESTER, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT), c -> true);
            as(username(declined));
            proposals.decline(declined.id(), declined.version(), ProposalReason.SCHEDULE_NOT_COMPATIBLE);
            remoteFallback();
            rejection();
            return true;
        } finally { SecurityContextHolder.setContext(previous); }
    }

    /** A requester with no psychological support within reach: only the remote Centre remains. */
    private void remoteFallback() {
        as("operator_internal");
        as("banco");
        var remote = professionals.registerRemoteForBanco(DemoOperatorIds.INTERNAL, new ProfessionalOfferCommand(
                DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, null, Set.of(DeliveryMode.REMOTE), null, weekdays(), List.of()));
        professionals.approve(remote.id(), remote.version());
        withoutProvider(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT).ifPresent(u -> processing(u, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT));
    }

    /** A request with no solution at all, rejected by the Banco: the requesting OPT sees the outcome. */
    private void rejection() {
        var measure = DemoCatalogSeed.FIRST_MEDICAL_ASSISTANCE;
        withoutProvider(measure).ifPresent(user -> {
            UUID id = processing(user, measure);
            var found = matching.findCandidates(id);
            if (found.complete() && found.candidates().isEmpty() && found.remoteFallback().isEmpty()) {
                lifecycle.rejectRequest(id, lifecycle.getForBanco(id).expectation(), LifecycleReason.NO_SUITABLE_PROVIDER, true);
            }
        });
    }

    /** First simulated organisation with no approved offer for the measure in its own or an adjacent municipality. */
    private Optional<String> withoutProvider(UUID measure) {
        as("banco");
        var approved = offers.listForBanco().stream()
                .filter(o -> o.measureId().equals(measure) && o.status() == ProviderOfferStatus.APPROVED).toList();
        var towns = approved.stream().map(o -> o.municipalityCode().orElse("")).collect(java.util.stream.Collectors.toSet());
        professionals.listForBanco().stream()
                .filter(o -> o.measureId().equals(measure) && o.status() == ProviderOfferStatus.APPROVED)
                .forEach(o -> towns.add(o.municipalityCode().orElse("")));
        for (int i = 3; i <= 40; i++) {
            String user = "opt_demo_%02d".formatted(i);
            var organization = organizationOf(user);
            if (organization.isEmpty()) continue;
            var own = territories.findOptTerritory(organization.get()).map(x -> x.municipalityCode()).orElse(null);
            if (own == null) continue;
            var reach = new HashSet<>(territories.adjacentCodes(own));
            reach.add(own);
            if (Collections.disjoint(reach, towns)) return Optional.of(user);
        }
        return Optional.empty();
    }

    private Optional<UUID> organizationOf(String username) {
        return offers.listForBanco().stream().map(ProviderOfferView::organizationId)
                .filter(id -> accounts.findAccount(id).map(a -> a.username().equals(username)).orElse(false)).findFirst();
    }

    /** Keeps the operator register consistent with the offers approved for the walkthrough. */
    private void describe(UUID id, String town, Set<UUID> measures) {
        var current = operators.detail(id);
        var o = current.operator();
        operators.update(id, current.version(), o.active(), new OperatorManagementService.ProfileData(o.firstName(),
                o.lastName(), o.type(),
                // Recapiti sintetici solo per gli operatori dimostrativi che non ne hanno.
                Objects.requireNonNullElse(o.email(), "operatore." + id.toString().substring(0, 8) + "@example.test"),
                Objects.requireNonNullElse(o.phone(), "+39 000 000 0000"), o.organizationId(), town, measures), null, null);
    }

    private void sendCommunications() {
        var salerno = Stream.of(REQUESTER, SECOND_REQUESTER, "opt_demo_03", "opt_demo_04")
                .map(this::organizationOf).flatMap(Optional::stream).collect(java.util.stream.Collectors.toSet());
        if (!salerno.isEmpty()) communications.createGroup(GROUP_OPT, ActorRole.OPT, salerno);
        var operators = communications.candidates(ActorRole.OPERATORE);
        if (!operators.isEmpty()) communications.createGroup(GROUP_OPERATORS, ActorRole.OPERATORE,
                operators.stream().map(r -> r.id()).collect(java.util.stream.Collectors.toSet()));
        communications.send(communications.preview(new Selection(ActorRole.OPT, null)),
                "Calendario delle consegne di gennaio",
                "Le consegne riprendono il 12 gennaio. Segnalate entro il 7 gennaio eventuali variazioni di orario.",
                List.of(new AttachmentUpload("calendario-consegne.txt",
                        "Consegne di gennaio: lunedì 12, mercoledì 21, venerdì 30.\n".getBytes(StandardCharsets.UTF_8))));
        if (!operators.isEmpty()) communications.send(communications.preview(new Selection(ActorRole.OPERATORE, null)),
                "Scadenza della scheda trimestrale",
                "La scheda del trimestre ottobre-dicembre va inviata entro il 15 gennaio dalla sezione Rendicontazione.",
                List.of());
    }

    private UUID submit(String requester, UUID measure) {
        as(requester);
        return requests.submitRequestForMeasure(measure);
    }

    private UUID processing(String requester, UUID measure) {
        UUID id = submit(requester, measure);
        as("banco");
        requests.startProcessing(id);
        return id;
    }

    private ProposalView propose(UUID request, java.util.function.Predicate<ProviderCandidateDto> wanted) {
        as("banco");
        var found = matching.findCandidates(request);
        var all = Stream.concat(found.candidates().stream(), found.remoteFallback().stream()).toList();
        var chosen = all.stream().filter(wanted).findFirst()
                .orElseThrow(() -> new IllegalStateException("Nessun candidato per lo scenario"));
        return proposals.propose(request, new ProposeCommand(chosen.offerId(), chosen.offerVersion(),
                reads.getForBanco(request).currentSearchCycle(),
                all.getFirst() == chosen ? ProposalSelectionReason.FOLLOW_RECOMMENDATION
                        : ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, false));
    }

    private ProposalView accept(ProposalView proposal) {
        as(username(proposal));
        return proposals.accept(proposal.id(), proposal.version());
    }

    private void appointment(UUID request, java.util.function.Predicate<ProviderCandidateDto> wanted, LocalDate day, boolean performed) {
        var assignment = accept(propose(request, wanted));
        as("banco");
        var town = territories.findOptTerritory(reads.getForBanco(request).request().organizationId())
                .map(x -> x.municipalityCode()).orElseThrow();
        var created = appointments.create(request, new CreateAppointmentCommand(assignment.id(), new AppointmentDetails(day,
                LocalTime.of(10, 0), LocalTime.of(11, 0), DeliveryMode.IN_PERSON, town, "Sede operativa",
                "Referente di sede", "0000000000", ""))).appointment();
        as(username(assignment));
        var confirmed = appointments.confirm(created.id(), created.version());
        as("banco");
        var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        if (performed) lifecycle.confirmPerformed(published.id(), published.version(), true);
    }

    /** The account that answers a proposal: the provider OPT or the programme operator. */
    private String username(ProposalView proposal) {
        if (proposal.provider().kind() == ProviderKind.OPT) {
            as("banco");
            return accounts.findAccount(proposal.provider().id()).orElseThrow().username();
        }
        return proposal.provider().id().equals(DemoOperatorIds.INTERNAL) ? "operator_internal" : "operator_external";
    }

    private static LocalDate workingDay(int offset) {
        LocalDate day = LocalDate.now(ZoneId.of("Europe/Rome")).plusDays(offset);
        while (day.getDayOfWeek().getValue() > 5) day = day.plusDays(offset < 0 ? -1 : 1);
        return day;
    }

    private static List<WeeklyAvailability> weekdays() {
        return IntStream.rangeClosed(1, 5)
                .mapToObj(d -> new WeeklyAvailability(DayOfWeek.of(d), LocalTime.of(9, 0), LocalTime.of(18, 0))).toList();
    }

    private void as(String name) {
        var user = users.loadUserByUsername(name);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }
}
