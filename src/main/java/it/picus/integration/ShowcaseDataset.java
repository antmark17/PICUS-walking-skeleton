package it.picus.integration;

import it.picus.catalog.api.*;
import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.territory.application.DemoTerritorySeed;
import it.picus.matching.api.*;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.reporting.api.*;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Optional, synthetic data only. Uses the same application contracts as the UI. */
@Component
@Profile("integrated-demo & showcase")
@Order(Integer.MAX_VALUE)
public class ShowcaseDataset implements ApplicationRunner {
    private static final String DB = "jdbc:h2:file:./.local-data/v36/picus-demo;DB_CLOSE_ON_EXIT=FALSE";
    private static final String TEST_DB = "jdbc:h2:mem:picus-showcase-test;DB_CLOSE_DELAY=-1";
    private static final String OPERATOR_TEST_DB = "jdbc:h2:mem:picus-showcase-operator-test;DB_CLOSE_DELAY=-1";
    private static final String A = DemoTerritorySeed.CENTRE, B = DemoTerritorySeed.NEIGHBOR;
    private static final UUID PSY = DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT;
    private static final UUID SCHOOL = DemoCatalogSeed.SCHOOL_SUPPORT;
    private static final UUID GUIDE = DemoCatalogSeed.SERVICE_GUIDANCE;
    private static final List<WeeklyAvailability> HOURS = Arrays.stream(DayOfWeek.values())
            .map(d -> new WeeklyAvailability(d, LocalTime.of(9, 0), LocalTime.of(17, 0))).toList();
    // Explicit, one-shot opt-in for the dedicated local demo database. Default tests unchanged.
    @Value("${picus.showcase.operator.scenarios:false}")
    private boolean operatorScenarios;
    private final String url;
    private final UserDetailsService users;
    private final DemoCatalogSeed baseCatalog;
    private final DemoTerritorySeed baseTerritory;
    private final CatalogUseCases catalog;
    private final TerritoryUseCases territory;
    private final ProviderOfferUseCases optOffers;
    private final ProfessionalOfferUseCases proOffers;
    private final RequestUseCases requests;
    private final MatchingUseCases matching;
    private final ProposalUseCases proposals;
    private final AppointmentUseCases appointments;
    private final RequestLifecycleUseCases lifecycle;
    private final QuarterlyReportUseCases reports;
    private final OptStatisticsUseCases stats;

    public ShowcaseDataset(@Value("${spring.datasource.url}") String url, UserDetailsService users,
            DemoCatalogSeed baseCatalog, DemoTerritorySeed baseTerritory,
            CatalogUseCases catalog, TerritoryUseCases territory, ProviderOfferUseCases optOffers,
            ProfessionalOfferUseCases proOffers, RequestUseCases requests, MatchingUseCases matching,
            ProposalUseCases proposals, AppointmentUseCases appointments, RequestLifecycleUseCases lifecycle,
            QuarterlyReportUseCases reports, OptStatisticsUseCases stats) {
        this.url = url; this.users = users; this.baseCatalog = baseCatalog; this.baseTerritory = baseTerritory;
        this.catalog = catalog; this.territory = territory; this.optOffers = optOffers; this.proOffers = proOffers;
        this.requests = requests; this.matching = matching; this.proposals = proposals; this.appointments = appointments;
        this.lifecycle = lifecycle; this.reports = reports; this.stats = stats;
    }

    @Override @Transactional
    public void run(ApplicationArguments args) {
        if (!DB.equals(url) && !TEST_DB.equals(url) && !OPERATOR_TEST_DB.equals(url)) throw new IllegalStateException("Showcase: usare esclusivamente il database dedicato V36 .local-data/v36/picus-demo");
        var previous = SecurityContextHolder.getContext();
        try {
            as("banco");
            if (!requests.listForBanco().isEmpty()) {
                if (operatorScenarios && (DB.equals(url) || OPERATOR_TEST_DB.equals(url))) enrichOperatorScenarios();
                LoggerFactory.getLogger(getClass()).info("SHOWCASE: database gia popolato; nessun dato sovrascritto");
                return;
            }
            // Existing runners may have the same ordering; their operations are idempotent.
            baseCatalog.run(args); baseTerritory.run(args);
            territory.registerMunicipality("DEMO-D", "Comune D (demo)");
            territory.registerMunicipality("DEMO-E", "Comune E (demo)");
            territory.registerMunicipality("DEMO-F", "Comune F (demo)");
            territory.setBorder(B, "DEMO-D", true);
            territory.setBorder("DEMO-D", "DEMO-E", true);
            territory.setBorder("DEMO-E", "DEMO-F", true);
            UUID legal = measure("Orientamento legale", true);
            UUID digital = measure("Alfabetizzazione digitale", true);
            UUID work = measure("Orientamento al lavoro", true);
            UUID language = measure("Supporto linguistico", true);
            UUID family = measure("Supporto alla genitorialità", true);
            UUID social = measure("Accompagnamento sociale", false);
            UUID health = measure("Orientamento sociosanitario", false);
            // 8 OPT offers: 6 approved, one pending, one rejected.
            UUID ap = opt("opt_a", PSY, 1), ac = opt("opt_a", SCHOOL, 1), ag = opt("opt_a", GUIDE, 1);
            UUID bp = opt("opt_b", PSY, 1), bc = opt("opt_b", SCHOOL, 1), bg = opt("opt_b", GUIDE, 1);
            opt("opt_a", digital, 0); opt("opt_b", language, 2);
            // 6 personal and 3 remote offers, with different review states.
            UUID ip = pro("operator_internal", PSY, A, 1), ic = pro("operator_internal", SCHOOL, A, 1);
            UUID eg = pro("operator_external", GUIDE, B, 1), ew = pro("operator_external", work, B, 1);
            pro("operator_internal", family, A, 0); pro("operator_external", digital, B, 3);
            UUID rl = remote(DemoOperatorIds.INTERNAL, legal, 1);
            UUID rd = remote(DemoOperatorIds.EXTERNAL, digital, 1);
            remote(DemoOperatorIds.INTERNAL, language, 0);
            LocalDate today = LocalDate.now(ZoneId.of("Europe/Rome"));
            // Each appointment has a separate day to avoid calendar collisions.
            flow("opt_b", SCHOOL, ac, "opt_a", A, today.minusDays(1), "performed", false);
            flow("opt_b", PSY, ip, "operator_internal", A, today.minusDays(2), "performed", true);
            flow("opt_a", GUIDE, eg, "operator_external", B, today.minusDays(3), "performed", false);
            flow("opt_a", legal, rl, "operator_internal", null, today.plusDays(1), "published", false);
            flow("opt_b", digital, rd, "operator_external", null, today.plusDays(2), "confirmed", false);
            flow("opt_a", PSY, bp, "opt_b", B, today.plusDays(3), "published", false);
            flow("opt_b", GUIDE, ag, "opt_a", A, today.plusDays(4), "published", false);
            flow("opt_a", SCHOOL, bc, "opt_b", B, today.plusDays(5), "confirmed", false);
            flow("opt_b", SCHOOL, ic, "operator_internal", A, today.plusDays(6), "pending", false);
            flow("opt_a", work, ew, "operator_external", B, today.plusDays(7), "pending", false);
            flow("opt_a", GUIDE, bg, "opt_b", B, today.plusDays(8), "pending", false);
            flow("opt_b", PSY, ap, "opt_a", A, today.plusDays(9), "cancelled", false);
            flow("opt_b", PSY, ap, "opt_a", A, today, "proposal", false);
            flow("opt_a", work, ew, "operator_external", B, today, "proposal", false);
            flow("opt_b", SCHOOL, ac, "opt_a", A, today, "declined", false);
            for (UUID id : List.of(PSY, SCHOOL, GUIDE, legal, family)) submit("opt_a", id);
            for (UUID id : List.of(PSY, work, digital)) processing("opt_b", id);
            UUID cancelled = processing("opt_a", social);
            lifecycle.cancelRequest(cancelled, lifecycle.getForBanco(cancelled).expectation(), LifecycleReason.OPT_WITHDRAWAL);
            UUID rejected = processing("opt_b", health);
            lifecycle.rejectRequest(rejected, lifecycle.getForBanco(rejected).expectation(), LifecycleReason.NO_SUITABLE_PROVIDER, true);
            int q = quarter(today);
            for (String user : List.of("opt_a", "opt_b")) {
                as(user);
                for (UUID id : List.of(PSY, SCHOOL, GUIDE)) stats.saveForMeasure(id, today.getYear(), q,
                        new SaveOptStatisticsCommand(null, new BeneficiaryStatisticsDto(40, 5, 8, 10, 2, 12, 20, 8, 6)));
            }
            LocalDate lastQuarter = today.withDayOfMonth(1).minusMonths((today.getMonthValue()-1)%3).minusDays(1);
            report("operator_internal", today, PSY, "draft");
            report("operator_external", today, GUIDE, "submitted");
            report("operator_internal", lastQuarter, PSY, "verified");
            report("operator_external", lastQuarter, GUIDE, "correction");
            if (operatorScenarios && (DB.equals(url) || OPERATOR_TEST_DB.equals(url))) enrichOperatorScenarios();
            as("banco");
            LoggerFactory.getLogger(getClass()).info("SHOWCASE READY: {} requests, {} appointments, {} OPT offers, {} professional/remote offers",
                    requests.listForBanco().size(), appointments.listForBanco().size(), optOffers.listForBanco().size(), proOffers.listForBanco().size());
        } finally { SecurityContextHolder.setContext(previous); }
    }
    /** Adds missing synthetic cases through the real application contracts. No updates to existing records. */
    private void enrichOperatorScenarios() {
        as("banco");
        var activeMeasures = catalog.listActiveMeasures().stream().map(MeasureView::id).toList();
        var eligible = proOffers.listForBanco().stream().filter(ProfessionalOfferView::eligible)
                .filter(o -> activeMeasures.contains(o.measureId())).toList();
        String optA = territory.getForBanco(DemoOrganizationIds.OPT_A).map(v -> v.municipalityCode()).orElse("");
        String optB = territory.getForBanco(DemoOrganizationIds.OPT_B).map(v -> v.municipalityCode()).orElse("");
        int added = 0;
        for (String user : List.of("operator_internal", "operator_external")) {
            UUID operator = user.equals("operator_internal") ? DemoOperatorIds.INTERNAL : DemoOperatorIds.EXTERNAL;
            var offers = eligible.stream().filter(o -> o.operatorId().equals(operator))
                    .filter(o -> o.kind() == ProviderKind.PICUS_REMOTE || o.municipalityCode()
                            .filter(town -> town.equals(optA) || town.equals(optB)).isPresent())
                    .sorted(Comparator.comparing(o -> o.kind() == ProviderKind.PICUS_REMOTE ? 0 : 1)).toList();
            if (offers.isEmpty()) {
                LoggerFactory.getLogger(getClass()).warn("SHOWCASE OPERATORE: nessuna offerta demo approvata candidabile per {}", user);
                continue;
            }
            as(user);
            var existing = proposals.listIncoming();
            long pending = existing.stream().filter(p -> p.status() == ProposalStatus.PENDING).count();
            for (long i = pending; i < 2; i++) {
                var offer = offers.get((int) i % offers.size());
                createOperatorDemoProposal(offer, optA, optB, (int) i);
                added++;
            }
            if (existing.stream().noneMatch(p -> p.status() == ProposalStatus.DECLINED)) {
                var p = createOperatorDemoProposal(offers.getFirst(), optA, optB, 0);
                as(user); proposals.decline(p.id(), p.version(), ProposalReason.SCHEDULE_NOT_COMPATIBLE);
                added++;
            }
            if (existing.stream().noneMatch(p -> p.status() == ProposalStatus.WITHDRAWN)) {
                var p = createOperatorDemoProposal(offers.getFirst(), optA, optB, 1);
                as("banco"); proposals.withdraw(p.id(), p.version(), ProposalReason.BANCO_REASSESSMENT);
                added++;
            }
            as(user);
            var assigned = appointments.listAssigned();
            if (assigned.stream().noneMatch(a -> a.status() == AppointmentStatus.PENDING_CONFIRMATION)) {
                if (createOperatorDemoAppointment(user, offers, optA, optB, false)) added++;
            }
            if (assigned.stream().noneMatch(a -> a.status() == AppointmentStatus.CANCELLED)) {
                if (createOperatorDemoAppointment(user, offers, optA, optB, true)) added++;
            }
            // Do not change any existing quarterly report; the original showcase already supplies report cases.
        }
        as("banco");
        LoggerFactory.getLogger(getClass()).info("SHOWCASE OPERATORE: {} nuovi scenari; nessun record preesistente modificato", added);
    }
    private ProposalView createOperatorDemoProposal(ProfessionalOfferView offer, String optA, String optB, int variant) {
        String requester = offer.kind() == ProviderKind.PICUS_REMOTE
                ? (variant % 2 == 0 ? "opt_a" : "opt_b")
                : (offer.municipalityCode().orElse("").equals(optA) ? "opt_a" : "opt_b");
        UUID id = processing(requester, offer.measureId());
        var result = matching.findCandidates(id);
        var ordered = Stream.concat(result.candidates().stream(), result.remoteFallback().stream()).toList();
        if (!result.complete()) throw new IllegalStateException("SHOWCASE OPERATORE: ricerca incompleta; aggiunta annullata");
        var candidate = ordered.stream().filter(c -> c.offerId().equals(offer.id())).findFirst().orElseThrow(
                () -> new IllegalStateException("SHOWCASE OPERATORE: offerta non candidabile; aggiunta annullata"));
        return proposals.propose(id, new ProposeCommand(candidate.offerId(), candidate.offerVersion(), 0,
                ordered.getFirst().offerId().equals(offer.id()) ? ProposalSelectionReason.FOLLOW_RECOMMENDATION
                        : ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, false));
    }
    private boolean createOperatorDemoAppointment(String user, List<ProfessionalOfferView> offers,
            String optA, String optB, boolean cancelled) {
        as("banco");
        var usedDays = appointments.listForBanco().stream().map(a -> a.details().date()).toList();
        LocalDate today = LocalDate.now(ZoneId.of("Europe/Rome"));
        for (var offer : offers) {
            var availability = new DeclaredAvailability(offer.availability(), offer.unavailability());
            for (int offset = 1; offset <= 60; offset++) {
                LocalDate day = today.plusDays(offset);
                if (usedDays.contains(day)) continue;
                for (var weekly : offer.availability()) {
                    if (weekly.day() != day.getDayOfWeek()) continue;
                    LocalTime start = weekly.start();
                    LocalTime end = start.plusMinutes(30);
                    if (!end.isAfter(start) || end.isAfter(weekly.end()) || !availability.covers(day.atTime(start), day.atTime(end))) continue;
                    DeliveryMode mode = offer.kind() == ProviderKind.PICUS_REMOTE || !offer.modes().contains(DeliveryMode.IN_PERSON)
                            ? DeliveryMode.REMOTE : DeliveryMode.IN_PERSON;
                    if (!offer.modes().contains(mode)) continue;
                    var details = new AppointmentDetails(day, start, end, mode, offer.municipalityCode().orElse(null),
                            offer.venue().orElse("Sede dimostrativa"), "Referente demo", "0000000000", "https://video.example.test/demo");
                    var p = createOperatorDemoProposal(offer, optA, optB, 0);
                    as(user); var assignment = proposals.accept(p.id(), p.version());
                    as("banco"); var a = appointments.create(p.requestId(), new CreateAppointmentCommand(assignment.id(), details)).appointment();
                    if (cancelled) {
                        as(user); a = appointments.confirm(a.id(), a.version());
                        as("banco"); a = appointments.publish(a.id(), a.version()).appointment();
                        lifecycle.cancelRequest(p.requestId(), lifecycle.getForBanco(p.requestId()).expectation(), LifecycleReason.OPT_WITHDRAWAL);
                    }
                    return true;
                }
            }
        }
        LoggerFactory.getLogger(getClass()).warn("SHOWCASE OPERATORE: nessuna fascia demo libera per {}", user);
        return false;
    }
    private void as(String name) {
        var user = users.loadUserByUsername(name);
        if (!user.isEnabled()) throw new IllegalStateException("Account demo non abilitato: " + name);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }
    private UUID measure(String name, boolean remote) {
        as("banco"); return catalog.createMeasure(new MeasureCommand(name, "Misura fittizia per il collaudo PICUS.", remote)).id();
    }
    private UUID opt(String user, UUID measure, int decision) {
        as(user); var offer = optOffers.submitOffer(new ProviderOfferCommand(measure, Set.of(DeliveryMode.IN_PERSON),
                "Sede dimostrativa " + (user.equals("opt_a") ? "OPT A" : "OPT B"), HOURS, List.of()));
        as("banco");
        if (decision == 1) offer = optOffers.approve(offer.id(), offer.version());
        if (decision == 2) offer = optOffers.reject(offer.id(), offer.version(), OfferReviewReason.DETAILS_TO_REVIEW);
        return offer.id();
    }
    private UUID pro(String user, UUID measure, String town, int decision) {
        as(user); var offer = proOffers.submitMine(new ProfessionalOfferCommand(measure, town,
                Set.of(DeliveryMode.IN_PERSON), "Studio dimostrativo", HOURS, List.of()));
        as("banco");
        if (decision == 1 || decision == 3) offer = proOffers.approve(offer.id(), offer.version());
        if (decision == 3) offer = proOffers.suspendForBanco(offer.id(), offer.version());
        return offer.id();
    }
    private UUID remote(UUID operator, UUID measure, int decision) {
        as("banco"); var offer = proOffers.registerRemoteForBanco(operator, new ProfessionalOfferCommand(measure,
                null, Set.of(DeliveryMode.REMOTE), null, HOURS, List.of()));
        if (decision == 1) offer = proOffers.approve(offer.id(), offer.version());
        return offer.id();
    }
    private UUID submit(String user, UUID measure) { as(user); return requests.submitRequestForMeasure(measure); }
    private UUID processing(String user, UUID measure) {
        UUID id = submit(user, measure); as("banco"); requests.startProcessing(id); return id;
    }
    private void flow(String requester, UUID measure, UUID offer, String recipient, String town,
            LocalDate day, String stage, boolean incomplete) {
        UUID id = processing(requester, measure);
        var result = matching.findCandidates(id);
        var ordered = Stream.concat(result.candidates().stream(), result.remoteFallback().stream()).toList();
        var candidate = ordered.stream().filter(c -> c.offerId().equals(offer)).findFirst().orElseThrow(
                () -> new IllegalStateException("Offerta demo non disponibile per " + measure + ": " + recipient));
        if (!result.complete()) throw new IllegalStateException("Ricerca demo incompleta");
        var proposal = proposals.propose(id, new ProposeCommand(offer, candidate.offerVersion(), 0,
                ordered.getFirst().offerId().equals(offer) ? ProposalSelectionReason.FOLLOW_RECOMMENDATION
                        : ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, false));
        if (stage.equals("proposal")) return;
        as(recipient);
        if (stage.equals("declined")) { proposals.decline(proposal.id(), proposal.version(), ProposalReason.SCHEDULE_NOT_COMPATIBLE); return; }
        var assignment = proposals.accept(proposal.id(), proposal.version());
        as("banco");
        var details = new AppointmentDetails(day, LocalTime.of(10, 0), incomplete ? null : LocalTime.of(11, 0),
                town == null ? DeliveryMode.REMOTE : DeliveryMode.IN_PERSON, town, "Sede dimostrativa",
                "Referente demo", "0000000000", "https://video.example.test/demo");
        var appointment = appointments.create(id, new CreateAppointmentCommand(assignment.id(), details)).appointment();
        if (stage.equals("pending")) return;
        as(recipient); appointment = appointments.confirm(appointment.id(), appointment.version());
        if (stage.equals("confirmed")) return;
        as("banco"); appointment = appointments.publish(appointment.id(), appointment.version()).appointment();
        if (stage.equals("performed")) lifecycle.confirmPerformed(appointment.id(), appointment.version(), true);
        if (stage.equals("cancelled")) lifecycle.cancelRequest(id, lifecycle.getForBanco(id).expectation(), LifecycleReason.OPT_WITHDRAWAL);
    }
    private static int quarter(LocalDate day) { return (day.getMonthValue()-1)/3+1; }
    private void report(String user, LocalDate day, UUID measure, String stage) {
        as(user); var summary = reports.createDraft(day.getYear(), quarter(day));
        var manual = new ManualActivityInput(null, day, LocalTime.of(14, 0), LocalTime.of(15, 0), measure,
                null, ActivityMode.REMOTE, null, 8, BeneficiaryType.COLLECTIVE);
        var detail = reports.saveDraft(summary.id(), new SaveQuarterlyReportCommand(summary.version(), List.of(manual),
                List.of(), new BeneficiaryStatisticsDto(8, 1, 2, 2, 0, 2, 5, 1, 1), ReportNote.DATI_AGGREGATI_DA_REGISTRI));
        if (stage.equals("draft")) return; // leaves verified incomplete activity available for import
        if (stage.equals("submitted")) {
            var imports = reports.listImportableActivities(summary.id()).stream().filter(CompletedActivityDto::hasRequiredDetails)
                    .map(a -> new ImportActivityInput(a.appointmentId(), 4, BeneficiaryType.COLLECTIVE)).toList();
            if (!imports.isEmpty()) detail = reports.importActivities(summary.id(), new ImportActivitiesCommand(detail.summary().version(), imports)).report();
        }
        detail = reports.submit(summary.id(), detail.summary().version(), true);
        if (stage.equals("submitted")) return;
        as("banco"); var review = reports.startReview(summary.id(), detail.summary().version());
        if (stage.equals("verified")) reports.verify(summary.id(), review.version());
        else reports.returnForCorrection(summary.id(), review.version(), CorrectionReason.STATISTICHE_INCOMPLETE);
    }
}
