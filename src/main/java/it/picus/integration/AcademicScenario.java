package it.picus.integration;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.communications.api.CommunicationModels.AttachmentUpload;
import it.picus.communications.api.CommunicationModels.Selection;
import it.picus.communications.api.CommunicationUseCases;
import it.picus.communications.email.EmailNotificationService;
import it.picus.identity.api.ActorRole;
import it.picus.identity.application.OptAccountManagementService;
import it.picus.matching.api.MatchingUseCases;
import it.picus.matching.api.ProviderCandidateDto;
import it.picus.matching.api.ProviderKind;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.operators.api.DutyRosterUseCases;
import it.picus.operators.application.OperatorManagementService;
import it.picus.providers.api.*;
import it.picus.reporting.api.*;
import it.picus.requests.api.*;
import it.picus.territory.domain.TerritoryRepository;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;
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
 * Academic walkthrough: requests in every relevant state, proposals, appointments, communications, availability and
 * quarterly reporting, created only through the public use cases (same rules and permissions as the interface). Runs
 * once, after the simulated offers. Operators answer as themselves, organisations as themselves.
 */
@Component
@Profile("academic")
@ConditionalOnProperty(name = "picus.academic.walkthrough", havingValue = "true")
public class AcademicScenario {
    private static final Logger LOG = LoggerFactory.getLogger(AcademicScenario.class);
    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    static final String GROUP_OPT = "OPT di Salerno";
    static final String GROUP_OPERATORS = "Operatori sul territorio";
    private static final String REQUESTER = "opt_demo_01", SECOND_REQUESTER = "opt_demo_02";
    private static final String INTERNAL = "operator_internal", EXTERNAL = "operator_external";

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
    private final EmailNotificationService emails;
    private final DutyRosterUseCases roster;
    private final QuarterlyReportUseCases reports;
    private final OptStatisticsUseCases statistics;
    private final OrganizationGeography geography;

    public AcademicScenario(RequestUseCases requests, RequestReadUseCases reads, ProposalUseCases proposals,
            AppointmentUseCases appointments, RequestLifecycleUseCases lifecycle, MatchingUseCases matching,
            ProviderOfferUseCases offers, ProfessionalOfferUseCases professionals, OptAccountManagementService accounts,
            TerritoryRepository territories, CommunicationUseCases communications, UserDetailsService users,
            OperatorManagementService operators, EmailNotificationService emails, DutyRosterUseCases roster,
            QuarterlyReportUseCases reports, OptStatisticsUseCases statistics, OrganizationGeography geography) {
        this.requests = requests; this.reads = reads; this.proposals = proposals; this.appointments = appointments;
        this.lifecycle = lifecycle; this.matching = matching; this.offers = offers; this.professionals = professionals;
        this.accounts = accounts; this.territories = territories; this.communications = communications; this.users = users;
        this.operators = operators; this.emails = emails; this.roster = roster; this.reports = reports;
        this.statistics = statistics; this.geography = geography;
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
            // Recapiti verificati prima degli invii, cosi la posta di prova mostra le notifiche.
            registerEmails();
            describe(DemoOperatorIds.INTERNAL, "065116", Set.of(DemoCatalogSeed.LEGAL_PROTECTION,
                    DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, DemoCatalogSeed.SCHOOL_SUPPORT));
            describe(DemoOperatorIds.EXTERNAL, "065037", Set.of(DemoCatalogSeed.LEGAL_PROTECTION));
            professional(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT);
            professional(DemoCatalogSeed.SCHOOL_SUPPORT);
            sendCommunications();
            availability();

            // 1. Candidates ready to be compared: every level of the ranking is visible.
            processing(REQUESTER, DemoCatalogSeed.LEGAL_PROTECTION);
            // 2. Just submitted.
            submit(SECOND_REQUESTER, DemoCatalogSeed.WELCOME_AND_LISTENING);
            // 3. Proposal waiting for a provider OPT.
            propose(processing(REQUESTER, DemoCatalogSeed.SCHOOL_SUPPORT), opt(SECOND_REQUESTER));
            // 4. Proposal waiting for the internal programme operator.
            propose(processing(SECOND_REQUESTER, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT), operator(DemoOperatorIds.INTERNAL));
            // 5. Accepted, appointment still to be scheduled.
            accept(propose(processing(SECOND_REQUESTER, DemoCatalogSeed.SCHOOL_SUPPORT), opt(REQUESTER)));
            // 6. Published appointments: at the seat of an OPT (with map) and with the external programme operator.
            appointment(processing(REQUESTER, DemoCatalogSeed.WELCOME_AND_LISTENING), opt(SECOND_REQUESTER), workingDay(3), false);
            appointment(processing(SECOND_REQUESTER, DemoCatalogSeed.LEGAL_PROTECTION),
                    operator(DemoOperatorIds.EXTERNAL), workingDay(4), false);
            // 7. Completed requests: they feed the quarterly sheets.
            var performed = workingDay(-4);
            appointment(processing(SECOND_REQUESTER, DemoCatalogSeed.SCHOOL_SUPPORT),
                    operator(DemoOperatorIds.INTERNAL), performed, true);
            appointment(processing(SECOND_REQUESTER, DemoCatalogSeed.WELCOME_AND_LISTENING),
                    opt(REQUESTER), workingDay(-6), true);
            // 8. A refusal: the request stays open for the next candidate.
            var declined = propose(processing(SECOND_REQUESTER, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT), opt(REQUESTER));
            as(username(declined));
            proposals.decline(declined.id(), declined.version(), ProposalReason.SCHEDULE_NOT_COMPATIBLE);
            remoteCentre();
            rejection();
            reporting(performed);
            return true;
        } finally { SecurityContextHolder.setContext(previous); }
    }

    private void registerEmails() {
        for (String user : List.of(REQUESTER, SECOND_REQUESTER)) {
            as("banco");
            organizationOf(user).ifPresent(id -> emails.registerSimulated(id, ActorRole.OPT, user + "@demo.picus.test"));
        }
        emails.registerSimulated(DemoOperatorIds.INTERNAL, ActorRole.OPERATORE, "operatore.interno@demo.picus.test");
    }

    private void professional(UUID measure) {
        as(INTERNAL);
        var offer = professionals.submitMine(new ProfessionalOfferCommand(measure, "065116", Set.of(DeliveryMode.IN_PERSON),
                "Sportello professionale", weekdays(), List.of()));
        as("banco");
        professionals.approve(offer.id(), offer.version());
    }

    /** Disponibilita dichiarate dall'operatore interno per le prossime quattro settimane. */
    private void availability() {
        as(INTERNAL);
        var day = LocalDate.now(ROME).plusDays(1);
        for (int i = 0; i < 28; i++, day = day.plusDays(1)) {
            if (day.getDayOfWeek() == DayOfWeek.MONDAY) roster.add(day, LocalTime.of(9, 0), LocalTime.of(13, 0));
            if (day.getDayOfWeek() == DayOfWeek.THURSDAY) roster.add(day, LocalTime.of(14, 30), LocalTime.of(17, 30));
        }
    }

    /**
     * A requester with no psychological support within reach: only the PICUS Centre remains. One request is left to be
     * assigned, a second one already has a published remote appointment.
     */
    private void remoteCentre() {
        as("banco");
        var remote = professionals.registerRemoteForBanco(DemoOperatorIds.INTERNAL, new ProfessionalOfferCommand(
                DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, null, Set.of(DeliveryMode.REMOTE), null, weekdays(), List.of()));
        professionals.approve(remote.id(), remote.version());
        withoutProvider(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT).ifPresent(user -> {
            UUID scheduled = processing(user, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT);
            var assignment = accept(propose(scheduled, operator(DemoOperatorIds.INTERNAL)));
            as("banco");
            publish(appointments.create(scheduled, new CreateAppointmentCommand(assignment.id(), new AppointmentDetails(
                    workingDay(5), LocalTime.of(15, 0), LocalTime.of(16, 0), DeliveryMode.REMOTE, null, null, null, null,
                    "https://video.example.test/centro-picus"))).appointment(), assignment);
            processing(user, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT);
        });
    }

    /** A request with no solution at all, rejected by the Banco: the requesting OPT sees the outcome. */
    private void rejection() {
        UUID id = processing(REQUESTER, DemoCatalogSeed.FIRST_MEDICAL_ASSISTANCE);
        var found = matching.findCandidates(id);
        if (found.complete() && found.candidates().isEmpty() && found.remoteFallback().isEmpty()) {
            lifecycle.rejectRequest(id, lifecycle.getForBanco(id).expectation(), LifecycleReason.NO_SUITABLE_PROVIDER, true);
        }
    }

    /** OPT statistics and operator sheets: one submitted with the completed activity, one still a draft. */
    private void reporting(LocalDate performed) {
        LocalDate today = LocalDate.now(ROME);
        var figures = new BeneficiaryStatisticsDto(40, 5, 8, 10, 2, 12, null, null, 6, 22, 18, 7, 13, 8);
        for (String user : List.of(REQUESTER, SECOND_REQUESTER)) {
            as(user);
            for (UUID measure : List.of(DemoCatalogSeed.SCHOOL_SUPPORT, DemoCatalogSeed.WELCOME_AND_LISTENING)) {
                statistics.saveForMeasure(measure, today.getYear(), quarter(today), new SaveOptStatisticsCommand(null, figures));
            }
        }
        sheet(INTERNAL, performed, DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, true);
        sheet(EXTERNAL, today, DemoCatalogSeed.LEGAL_PROTECTION, false);
    }

    private void sheet(String user, LocalDate day, UUID measure, boolean submit) {
        as(user);
        var summary = reports.createDraft(day.getYear(), quarter(day));
        var manual = new ManualActivityInput(null, day, LocalTime.of(14, 0), LocalTime.of(15, 0), measure,
                null, ActivityMode.REMOTE, null, 8, BeneficiaryType.COLLECTIVE);
        var detail = reports.saveDraft(summary.id(), new SaveQuarterlyReportCommand(summary.version(), List.of(manual),
                List.of(), new BeneficiaryStatisticsDto(8, 1, 2, 2, 0, 2, null, null, 1, 5, 3, 2, 3, 1), ReportNote.DATI_AGGREGATI_DA_REGISTRI));
        if (!submit) return;
        var imports = reports.listImportableActivities(summary.id()).stream().filter(CompletedActivityDto::hasRequiredDetails)
                .map(a -> new ImportActivityInput(a.appointmentId(), 4, BeneficiaryType.COLLECTIVE)).toList();
        if (!imports.isEmpty()) {
            detail = reports.importActivities(summary.id(), new ImportActivitiesCommand(detail.summary().version(), imports)).report();
        }
        reports.submit(summary.id(), detail.summary().version(), true);
    }

    /** First simulated organisation with no approved offer for the measure in its own or an adjacent municipality. */
    private Optional<String> withoutProvider(UUID measure) {
        as("banco");
        var approved = offers.listForBanco().stream()
                .filter(o -> o.measureId().equals(measure) && o.status() == ProviderOfferStatus.APPROVED).toList();
        var towns = approved.stream().map(o -> o.municipalityCode().orElse("")).collect(Collectors.toSet());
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
        as("banco");
        var current = operators.detail(id);
        var o = current.operator();
        operators.update(id, current.version(), o.active(), new OperatorManagementService.ProfileData(o.firstName(),
                o.lastName(), o.type(),
                // Recapiti sintetici solo per gli operatori dimostrativi che non ne hanno.
                Objects.requireNonNullElse(o.email(), "operatore." + id.toString().substring(0, 8) + "@example.test"),
                Objects.requireNonNullElse(o.phone(), "+39 000 000 0000"), o.organizationId(), town, measures), null, null);
    }

    private void sendCommunications() {
        as("banco");
        var salerno = Stream.of(REQUESTER, SECOND_REQUESTER, "opt_demo_03", "opt_demo_04")
                .map(this::organizationOf).flatMap(Optional::stream).collect(Collectors.toSet());
        if (!salerno.isEmpty()) communications.createGroup(GROUP_OPT, ActorRole.OPT, salerno);
        var staff = communications.candidates(ActorRole.OPERATORE);
        if (!staff.isEmpty()) communications.createGroup(GROUP_OPERATORS, ActorRole.OPERATORE,
                staff.stream().map(r -> r.id()).collect(Collectors.toSet()));
        communications.send(communications.preview(new Selection(ActorRole.OPT, null)),
                "Calendario delle consegne di gennaio",
                "Le consegne riprendono il 12 gennaio. Segnalate entro il 7 gennaio eventuali variazioni di orario.",
                List.of(new AttachmentUpload("calendario-consegne.txt",
                        "Consegne di gennaio: lunedì 12, mercoledì 21, venerdì 30.\n".getBytes(StandardCharsets.UTF_8))));
        if (!staff.isEmpty()) communications.send(communications.preview(new Selection(ActorRole.OPERATORE, null)),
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

    private Predicate<ProviderCandidateDto> opt(String username) {
        as("banco");
        UUID id = organizationOf(username).orElseThrow();
        return c -> c.provider().id().equals(id);
    }

    private static Predicate<ProviderCandidateDto> operator(UUID id) {
        return c -> c.provider().id().equals(id);
    }

    private ProposalView propose(UUID request, Predicate<ProviderCandidateDto> wanted) {
        as("banco");
        var found = matching.findCandidates(request);
        var all = Stream.concat(found.candidates().stream(), found.remoteFallback().stream()).toList();
        var chosen = all.stream().filter(wanted).findFirst()
                .orElseThrow(() -> new IllegalStateException("Nessun candidato per lo scenario su "
                        + reads.getForBanco(request).request().measureId() + ", disponibili " + all.stream()
                        .map(c -> c.provider().kind() + " " + c.area() + " " + c.provider().id()).toList()));
        return proposals.propose(request, new ProposeCommand(chosen.offerId(), chosen.offerVersion(),
                reads.getForBanco(request).currentSearchCycle(),
                all.getFirst() == chosen ? ProposalSelectionReason.FOLLOW_RECOMMENDATION
                        : ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, false));
    }

    private ProposalView accept(ProposalView proposal) {
        as(username(proposal));
        return proposals.accept(proposal.id(), proposal.version());
    }

    private void appointment(UUID request, Predicate<ProviderCandidateDto> wanted, LocalDate day, boolean performed) {
        var assignment = accept(propose(request, wanted));
        as("banco");
        var created = appointments.create(request,
                new CreateAppointmentCommand(assignment.id(), inPerson(assignment, request, day))).appointment();
        var published = publish(created, assignment);
        if (performed) lifecycle.confirmPerformed(published.id(), published.version(), true);
    }

    /** At the provider's seat when an organisation delivers, with its known position; otherwise in the requester's town. */
    private AppointmentDetails inPerson(ProposalView assignment, UUID request, LocalDate day) {
        boolean organization = assignment.provider().kind() == ProviderKind.OPT;
        UUID seat = organization ? assignment.provider().id() : reads.getForBanco(request).request().organizationId();
        var town = territories.findOptTerritory(seat).map(x -> x.municipalityCode()).orElseThrow();
        var profile = geography.profiles().get(seat);
        String venue = profile == null || profile.address().isBlank() ? "Sede operativa"
                : PlaceSearchService.readable(profile.address());
        var position = profile == null || profile.latitude() == null ? null
                : new AppointmentPosition(profile.latitude(), profile.longitude(), !"precise".equals(profile.precision()));
        return new AppointmentDetails(day, LocalTime.of(10, 0), LocalTime.of(11, 0), DeliveryMode.IN_PERSON, town, venue,
                "Referente di sede", "089 000000", "", position);
    }

    private AppointmentView publish(AppointmentView created, ProposalView assignment) {
        as(username(assignment));
        var confirmed = appointments.confirm(created.id(), created.version());
        as("banco");
        return appointments.publish(confirmed.id(), confirmed.version()).appointment();
    }

    /** The account that answers a proposal: the provider OPT or the programme operator. */
    private String username(ProposalView proposal) {
        if (proposal.provider().kind() == ProviderKind.OPT) {
            as("banco");
            return accounts.findAccount(proposal.provider().id()).orElseThrow().username();
        }
        return proposal.provider().id().equals(DemoOperatorIds.INTERNAL) ? INTERNAL : EXTERNAL;
    }

    private static int quarter(LocalDate day) {
        return (day.getMonthValue() - 1) / 3 + 1;
    }

    private static LocalDate workingDay(int offset) {
        LocalDate day = LocalDate.now(ROME).plusDays(offset);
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
