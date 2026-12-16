package it.picus.integration;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.identity.application.OptAccountManagementService;
import it.picus.operators.api.DemoOperatorIds;
import it.picus.requests.api.*;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import it.picus.organizations.official.OrganizationOriginRepository;
import it.picus.providers.api.*;
import it.picus.territory.application.IstatMunicipalities;
import it.picus.territory.domain.TerritoryRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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
 * SIMULATED offers for the video demonstration: nothing here was declared by the real organisations. Explicit opt-in,
 * only on a dedicated database, through the same services and approval workflow as the UI. Fixed seed; organisations
 * that already have an account or an offer are left untouched.
 */
@Component
@Profile("integrated-demo")
@ConditionalOnProperty(name = "picus.demo.synthetic", havingValue = "true")
public class SyntheticDemoDataset {
    private static final Logger LOG = LoggerFactory.getLogger(SyntheticDemoDataset.class);
    static final String USERNAME_PREFIX = "opt_demo_";
    private static final long SEED = 2026L;
    private static final Map<String, Integer> QUOTA = new LinkedHashMap<>();
    static { QUOTA.put("SA", 14); QUOTA.put("NA", 12); QUOTA.put("CE", 5); QUOTA.put("AV", 4); QUOTA.put("BN", 3); }
    /** Guaranteed scenarios: several providers in one town and more next to it. ISTAT code to organisations. */
    private static final Map<String, Integer> CLUSTERS = new LinkedHashMap<>();
    static { CLUSTERS.put("065116", 4); CLUSTERS.put("065099", 2); CLUSTERS.put("063049", 4); }
    private static final List<UUID> SHARED = List.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, DemoCatalogSeed.SCHOOL_SUPPORT,
            DemoCatalogSeed.FOOD_EDUCATION);
    private static final List<UUID> MEASURES = List.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, DemoCatalogSeed.SCHOOL_SUPPORT,
            DemoCatalogSeed.SERVICE_GUIDANCE, DemoCatalogSeed.WELCOME_AND_LISTENING, DemoCatalogSeed.SERVICE_ACCOMPANIMENT,
            DemoCatalogSeed.FOOD_EDUCATION, DemoCatalogSeed.FAMILY_BUDGET, DemoCatalogSeed.ADULT_EDUCATION,
            DemoCatalogSeed.JOB_SEARCH, DemoCatalogSeed.FIRST_MEDICAL_ASSISTANCE, DemoCatalogSeed.LEGAL_PROTECTION);

    /**
     * Ranking scenario (food education, a measure no existing professional offers): a Salerno requester sees a same-town
     * programme operator against a busier neighbouring OPT. The workload comes from requests of other Salerno OPTs,
     * because a provider can only serve its own or a directly adjacent municipality.
     */
    private static final String REQUESTER_TOWN = "065116", NEIGHBOR_TOWN = "065099", EXTERNAL_TOWN = "065037";
    static final int NEIGHBOR_LOAD = 5;

    private final RequestUseCases requests;
    private final RequestReadUseCases reads;
    private final ProposalUseCases proposals;
    private final AppointmentUseCases appointments;
    private final ProfessionalOfferUseCases professionals;
    private final OrganizationRepository organizations;
    private final OrganizationOriginRepository origins;
    private final TerritoryRepository territories;
    private final OrganizationGeography geography;
    private final OptAccountManagementService accounts;
    private final ProviderOfferUseCases offers;
    private final UserDetailsService users;
    private final String url;
    private final String password;

    public SyntheticDemoDataset(OrganizationRepository organizations, OrganizationOriginRepository origins,
            TerritoryRepository territories, OrganizationGeography geography, OptAccountManagementService accounts,
            ProviderOfferUseCases offers, ProfessionalOfferUseCases professionals, RequestUseCases requests,
            RequestReadUseCases reads, ProposalUseCases proposals, AppointmentUseCases appointments, UserDetailsService users, @Value("${spring.datasource.url}") String url,
            @Value("${PICUS_DEMO_PASSWORD:}") String password) {
        this.organizations = organizations; this.origins = origins; this.territories = territories;
        this.geography = geography; this.accounts = accounts; this.offers = offers; this.users = users;
        this.url = url; this.password = password;
        this.professionals = professionals; this.requests = requests; this.reads = reads;
        this.proposals = proposals; this.appointments = appointments;
    }

    @Order(3)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        int added = populate();
        LOG.info("DATASET SIMULATO: {} offerte dimostrative aggiunte", added);
        try {
            if (rankingScenario()) LOG.info("DATASET SIMULATO: scenario di ordinamento candidati preparato");
        } catch (RuntimeException e) {
            LOG.warn("DATASET SIMULATO: scenario di ordinamento non preparato ({}). Ricreare la copia con -Reset.", e.getMessage());
        }
    }

    static boolean dedicated(String url) {
        return url.startsWith("jdbc:h2:mem:") || url.contains("picus-video") || url.contains("picus-academic");
    }

    public int populate() {
        if (!dedicated(url)) throw new IllegalStateException("Dataset simulato: usare solo un database dedicato (picus-video o picus-academic)");
        var previous = SecurityContextHolder.getContext();
        try {
            int added = 0, number = 0;
            Random random = new Random(SEED);
            for (Selected s : select()) {
                String username = USERNAME_PREFIX + String.format("%02d", ++number);
                Organization o = s.organization();
                as("banco");
                if (accounts.findAccount(o.id()).isPresent()
                        || offers.listForBanco().stream().anyMatch(x -> x.organizationId().equals(o.id()))) continue;
                Set<UUID> chosen = new LinkedHashSet<>();
                if (s.scenario()) chosen.addAll(SHARED);
                var shuffled = new ArrayList<>(MEASURES);
                Collections.shuffle(shuffled, random);
                int target = 2 + random.nextInt(2);
                for (UUID m : shuffled) if (chosen.size() < target) chosen.add(m);
                accounts.createAccount(o.id(), username, password);
                for (UUID measure : chosen) {
                    as(username);
                    var offer = offers.submitOffer(new ProviderOfferCommand(measure, Set.of(DeliveryMode.IN_PERSON),
                            venue(o), s.scenario() ? weekdays() : availability(random), List.of()));
                    as("banco");
                    offers.approve(offer.id(), offer.version());
                    added++;
                }
            }
            return added;
        } finally { SecurityContextHolder.setContext(previous); }
    }

    /**
     * Adds two programme operators (one in the requester's town with one active appointment) and gives a neighbouring OPT
     * five active appointments, so the ranking rule is visible: territory first, then provider type, then workload.
     * Everything goes through the public use cases. Returns false when already present or not applicable.
     */
    public boolean rankingScenario() {
        if (!dedicated(url)) throw new IllegalStateException("Dataset simulato: usare solo un database dedicato (picus-video o picus-academic)");
        var previous = SecurityContextHolder.getContext();
        try {
            UUID measure = DemoCatalogSeed.FOOD_EDUCATION;
            as("banco");
            if (professionals.listForBanco().stream().anyMatch(o -> o.operatorId().equals(DemoOperatorIds.INTERNAL)
                    && o.measureId().equals(measure))) return false;
            var synthetic = offers.listForBanco().stream().filter(o -> o.measureId().equals(measure)
                    && synthetic(o.organizationId())).toList();
            var neighbor = synthetic.stream().filter(o -> o.municipalityCode().filter(NEIGHBOR_TOWN::equals).isPresent()).findFirst();
            var requesters = synthetic.stream().filter(o -> o.municipalityCode().filter(REQUESTER_TOWN::equals).isPresent())
                    .map(o -> accounts.findAccount(o.organizationId()).orElseThrow().username()).sorted().toList();
            if (neighbor.isEmpty() || requesters.isEmpty()) return false;
            var internal = professional("operator_internal", measure, REQUESTER_TOWN);
            professional("operator_external", measure, EXTERNAL_TOWN);
            String provider = accounts.findAccount(neighbor.get().organizationId()).orElseThrow().username();
            var day = LocalDate.now().plusDays(1);
            for (int i = 0; i <= NEIGHBOR_LOAD; i++) {
                boolean operator = i == 0;
                do day = day.plusDays(1); while (day.getDayOfWeek().getValue() > 5);
                assign(requesters.get(i % requesters.size()), measure, operator ? internal.id() : neighbor.get().id(),
                        operator ? "operator_internal" : provider, operator ? REQUESTER_TOWN : NEIGHBOR_TOWN, day);
            }
            return true;
        } finally { SecurityContextHolder.setContext(previous); }
    }

    private ProfessionalOfferView professional(String username, UUID measure, String town) {
        as(username);
        var offer = professionals.submitMine(new ProfessionalOfferCommand(measure, town, Set.of(DeliveryMode.IN_PERSON),
                "Sportello professionale", weekdays(), List.of()));
        as("banco");
        return professionals.approve(offer.id(), offer.version());
    }

    private void assign(String requester, UUID measure, UUID offerId, String provider, String town, LocalDate day) {
        as(requester);
        UUID request = requests.submitRequestForMeasure(measure);
        as("banco");
        requests.startProcessing(request);
        long version = offers.listForBanco().stream().filter(o -> o.id().equals(offerId)).map(ProviderOfferView::version)
                .findFirst().orElseGet(() -> professionals.listForBanco().stream().filter(o -> o.id().equals(offerId))
                        .findFirst().orElseThrow().version());
        var proposal = proposals.propose(request, new ProposeCommand(offerId, version, reads.getForBanco(request).currentSearchCycle(),
                ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, true));
        as(provider);
        proposals.accept(proposal.id(), proposal.version());
        as("banco");
        appointments.create(request, new CreateAppointmentCommand(proposal.id(), new AppointmentDetails(day, LocalTime.of(10, 0),
                LocalTime.of(11, 0), DeliveryMode.IN_PERSON, town, "Sede operativa",
                "Referente di sede", "0000000000", "")));
    }

    private static List<WeeklyAvailability> weekdays() {
        return java.util.stream.IntStream.rangeClosed(1, 5)
                .mapToObj(d -> new WeeklyAvailability(DayOfWeek.of(d), LocalTime.of(9, 0), LocalTime.of(18, 0))).toList();
    }

    private static String venue(Organization o) {
        return o.address() == null || o.address().isBlank() ? o.city() : o.address();
    }

    /** Simulated data is recognised by its account, never by a label shown to users. */
    private boolean synthetic(UUID organizationId) {
        return accounts.findAccount(organizationId).map(a -> a.username().startsWith(USERNAME_PREFIX)).orElse(false);
    }

    private record Selected(Organization organization, boolean scenario) {}

    /** Deterministic: official organisations with a municipality, geolocated ones first, then by fixed-seed order. */
    private List<Selected> select() {
        var profiles = geography.profiles();
        var official = new HashMap<UUID, String>();
        origins.findAll().forEach(x -> official.put(x.organizationId(), x.provinceCode()));
        var pool = new ArrayList<>(organizations.findAll().stream()
                .filter(o -> official.containsKey(o.id()) && territories.findOptTerritory(o.id()).isPresent()).toList());
        pool.sort(Comparator.comparing(o -> o.id().toString()));
        Collections.shuffle(pool, new Random(SEED));
        pool.sort(Comparator.comparing(o -> profiles.get(o.id()).latitude() == null));
        var selected = new LinkedHashMap<UUID, Selected>();
        var taken = new HashMap<String, Integer>();
        CLUSTERS.forEach((code, wanted) -> pool.stream()
                .filter(o -> territories.findOptTerritory(o.id()).orElseThrow().municipalityCode().equals(code))
                .limit(wanted).forEach(o -> {
                    selected.put(o.id(), new Selected(o, true));
                    taken.merge(official.get(o.id()), 1, Integer::sum);
                }));
        QUOTA.forEach((province, quota) -> pool.stream()
                .filter(o -> province.equals(official.get(o.id())) && !selected.containsKey(o.id()))
                .limit(Math.max(0, quota - taken.getOrDefault(province, 0)))
                .forEach(o -> selected.put(o.id(), new Selected(o, false))));
        return List.copyOf(selected.values());
    }

    private static List<WeeklyAvailability> availability(Random random) {
        var days = new ArrayList<>(List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY));
        Collections.shuffle(days, random);
        boolean morning = random.nextBoolean();
        return days.subList(0, 2 + random.nextInt(3)).stream().sorted()
                .map(d -> new WeeklyAvailability(d, LocalTime.of(morning ? 9 : 15, 0), LocalTime.of(morning ? 13 : 18, 0))).toList();
    }

    private void as(String name) {
        var user = users.loadUserByUsername(name);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }
}
