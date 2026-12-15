package it.picus.organizations.official;

import it.picus.anncsu.api.AddressLookup;
import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.api.AddressResolution;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import it.picus.geocoding.application.AddressParts;
import it.picus.geocoding.application.GeocodeBudget;
import it.picus.geocoding.application.OrganizationLocationService;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Loads the official OPT list into the registry and places it on the map. Two independent, repeatable steps:
 * {@link #importOrganizations} (registry only: no accounts, offers, availability or messages are created) and
 * {@link #geolocate} (resumable; ANNCSU first, Geoapify only where needed). {@code dryRun} never writes.
 */
@Service
public class OfficialOptImporter {

    private static final Logger LOG = LoggerFactory.getLogger(OfficialOptImporter.class);

    private final OrganizationRepository organizations;
    private final OrganizationOriginRepository origins;
    private final OrganizationLocationService locations;
    private final AddressLookup anncsu;
    private final GeocodeBudget budget;
    private final Clock clock;
    private final int maxProviderCalls;

    @org.springframework.beans.factory.annotation.Autowired
    public OfficialOptImporter(OrganizationRepository organizations, OrganizationOriginRepository origins,
            OrganizationLocationService locations, AddressLookup anncsu, GeocodeBudget budget,
            @Value("${picus.official-opt.max-provider-calls:1500}") int maxProviderCalls) {
        this(organizations, origins, locations, anncsu, budget, Clock.systemUTC(), maxProviderCalls);
    }

    OfficialOptImporter(OrganizationRepository organizations, OrganizationOriginRepository origins,
            OrganizationLocationService locations, AddressLookup anncsu, GeocodeBudget budget, Clock clock, int maxProviderCalls) {
        this.organizations = organizations; this.origins = origins; this.locations = locations; this.anncsu = anncsu;
        this.budget = budget; this.clock = clock; this.maxProviderCalls = maxProviderCalls;
    }

    // ------------------------------------------------------------------------------------------------ registry

    public record Anomaly(String code, String organization, String city, String detail) {}

    public record ImportReport(boolean dryRun, String sourceSha256, int sourceRows, int declaredTotal, boolean declaredComplete,
                               Map<String, Integer> sourcePerProvince, Map<String, Integer> declaredPerProvince,
                               int created, int alreadyImported, int skippedExistingManual, int duplicateKeysInSource,
                               List<Anomaly> anomalies, List<String> notes) {}

    public ImportReport importOrganizations(OfficialOptDataset data, boolean dryRun) {
        Map<String, Integer> perProvince = new TreeMap<>();
        Map<String, Organization> manual = new HashMap<>();
        Set<UUID> official = new HashSet<>();
        origins.findAll().forEach(o -> official.add(o.organizationId()));
        for (Organization o : organizations.findAll()) {
            if (!official.contains(o.id())) manual.put(OfficialOptKeys.key(o.name(), o.city() == null ? "" : o.city()), o);
        }
        Set<String> seen = new HashSet<>();
        Map<String, List<String>> citiesByName = new HashMap<>();
        for (OfficialOptRecord r : data.records()) {
            perProvince.merge(r.province(), 1, Integer::sum);
            citiesByName.computeIfAbsent(it.picus.anncsu.application.AddressNormalizer.normalize(r.name()), k -> new ArrayList<>()).add(r.city());
        }
        List<Anomaly> anomalies = new ArrayList<>();
        int created = 0, already = 0, skipped = 0, duplicates = 0;
        for (OfficialOptRecord r : data.records()) {
            String key = OfficialOptKeys.key(r.name(), r.city());
            UUID id = OfficialOptKeys.id(key);
            collectAnomalies(r, citiesByName, anomalies);
            if (!seen.add(key)) { duplicates++; anomalies.add(new Anomaly("DUPLICATE_IN_SOURCE", r.name(), r.city(), "stessa denominazione e comune")); continue; }
            if (official.contains(id) || origins.existsById(id)) { already++; continue; }
            Organization existing = manual.get(key);
            if (existing != null || organizations.findById(id).isPresent()) {
                skipped++;
                anomalies.add(new Anomaly("EXISTING_NOT_OVERWRITTEN", r.name(), r.city(),
                        "esiste gia' un'organizzazione con stessa denominazione e comune: non modificata, da verificare a mano"));
                continue;
            }
            created++;
            if (!dryRun) {
                organizations.create(new Organization(id, r.name(), r.address().isBlank() ? null : r.address(), null, r.city(), null, null, null));
                origins.save(new OrganizationOriginEntity(id, OfficialOptKeys.ORIGIN, key, "pagina " + r.sourcePage(), OfficialOptKeys.provinceCode(r.province()), clock.instant()));
            }
        }
        List<String> notes = new ArrayList<>();
        if (data.declaredTotal() != data.records().size()) notes.add("Il totale dichiarato (" + data.declaredTotal() + ") non coincide con le righe lette (" + data.records().size() + ").");
        if (data.filter() != null && data.filter().matches(".*\\((\\d+)\\).*") && !data.filter().contains("(" + data.records().size() + ")")) {
            notes.add("Il filtro della fonte (\"" + data.filter() + "\") indica un conteggio diverso dalle righe estratte (" + data.records().size() + "): da confermare con il Banco.");
        }
        data.declaredPerProvince().forEach((p, n) -> { if (!n.equals(perProvince.get(p))) notes.add("Provincia " + p + ": dichiarate " + n + ", lette " + perProvince.get(p) + "."); });
        notes.add("Codici fiscali, codici struttura, CAP, referenti e contatti non sono presenti nella fonte e non sono stati inventati.");
        notes.add("Nessun account, competenza, disponibilita' o comunicazione e' stata creata.");
        return new ImportReport(dryRun, data.sha256(), data.records().size(), data.declaredTotal(), data.declaredComplete(), perProvince,
                data.declaredPerProvince(), created, already, skipped, duplicates, anomalies, notes);
    }

    private static void collectAnomalies(OfficialOptRecord r, Map<String, List<String>> citiesByName, List<Anomaly> out) {
        AddressParts.Parts p = AddressParts.splitForLocation(r.address());
        if (r.address().isBlank()) out.add(new Anomaly("MISSING_ADDRESS", r.name(), r.city(), ""));
        else if (p.civic().isBlank()) out.add(new Anomaly("MISSING_CIVIC", r.name(), r.city(), r.address()));
        if (r.address().indexOf('\uFFFD') >= 0) out.add(new Anomaly("BAD_ENCODING_IN_SOURCE", r.name(), r.city(), r.address()));
        if (OfficialOptKeys.provinceCode(r.province()) == null) out.add(new Anomaly("UNKNOWN_PROVINCE", r.name(), r.city(), r.province()));
        else if ("PZ".equals(OfficialOptKeys.provinceCode(r.province()))) out.add(new Anomaly("OUTSIDE_CAMPANIA", r.name(), r.city(), "provincia di Potenza (Basilicata)"));
        if (citiesByName.get(it.picus.anncsu.application.AddressNormalizer.normalize(r.name())).size() > 1) {
            out.add(new Anomaly("HOMONYM_DIFFERENT_COMUNE", r.name(), r.city(), "stessa denominazione in comuni diversi: considerate organizzazioni distinte"));
        }
    }

    // ------------------------------------------------------------------------------------------- geolocation

    public record Row(UUID id, String name, String city, String province, String address, String status, String source,
                      String level, String reliability, boolean exact, String reason) {}

    public record GeoReport(boolean dryRun, int organizations, int processed, int alreadyDone, int anncsuLocated,
                            int geoapifyLocated, int precise, int approximate, int notLocated, int needsConfirmation,
                            int pendingRetry, int providerCalls, int budgetUsedToday, boolean stoppedEarly, String stopReason,
                            Map<String, Integer> byStatus, List<Row> rows) {}

    /** Geolocates every official OPT that has no conclusive position yet. */
    public GeoReport geolocate(boolean dryRun) { return geolocate(dryRun, false); }

    /**
     * @param reevaluate also reconsider organizations whose previous outcome was negative (not located, to confirm), e.g. after
     *                   the algorithm improved; positions already obtained are never touched or downgraded
     */
    public GeoReport geolocate(boolean dryRun, boolean reevaluate) {
        List<OrganizationOriginEntity> official = origins.findByOrigin(OfficialOptKeys.ORIGIN);
        LocalDate day = clock.instant().atZone(ZoneOffset.UTC).toLocalDate();
        int usedBefore = budget.used(day);
        List<Row> rows = new ArrayList<>();
        Map<String, Integer> byStatus = new TreeMap<>();
        int already = 0, processed = 0, anncsuN = 0, geoN = 0, precise = 0, approx = 0, notLoc = 0, confirm = 0, retry = 0;
        boolean stopped = false;
        String reason = null;
        List<Organization> orgs = new ArrayList<>();
        Map<UUID, String> provinces = new HashMap<>();
        for (OrganizationOriginEntity o : official) {
            organizations.findById(o.organizationId()).ifPresent(orgs::add);
            provinces.put(o.organizationId(), o.provinceCode());
        }
        orgs.sort(java.util.Comparator.comparing(Organization::name).thenComparing(o -> o.city() == null ? "" : o.city()));
        for (Organization o : orgs) {
            String province = provinces.get(o.id());
            OrganizationLocation loc = locations.current(o.id(), o.city(), o.address()).orElse(null);
            if (loc != null && !loc.needsRetry() && (!reevaluate || loc.hasPosition())) {
                already++;
                rows.add(row(o, province, loc, null));
                tally(byStatus, loc);
                if (loc.hasPosition()) { if (loc.source().name().equals("ANNCSU")) anncsuN++; else geoN++; if (loc.exact()) precise++; else approx++; }
                else if (loc.status() == LocationStatus.NEEDS_CONFIRMATION) confirm++; else notLoc++;
                continue;
            }
            if (dryRun) {
                rows.add(previewRow(o, province));
                processed++;
                continue;
            }
            if (budget.used(day) - usedBefore >= maxProviderCalls) {
                stopped = true; reason = "limite di chiamate al provider per esecuzione (" + maxProviderCalls + ") raggiunto";
                break;
            }
            loc = locations.refresh(o.id(), o.city(), o.address(), province);
            processed++;
            rows.add(row(o, province, loc, null));
            tally(byStatus, loc);
            if (loc.hasPosition()) { if (loc.source().name().equals("ANNCSU")) anncsuN++; else geoN++; if (loc.exact()) precise++; else approx++; }
            else if (loc.needsRetry()) retry++;
            else if (loc.status() == LocationStatus.NEEDS_CONFIRMATION) confirm++;
            else notLoc++;
            if (loc.anncsuStatus() != null && (loc.anncsuStatus().equals(OrganizationLocation.RETRY_PREFIX + "QUOTA_EXHAUSTED")
                    || loc.anncsuStatus().equals(OrganizationLocation.RETRY_PREFIX + "API_KEY_REJECTED"))) {
                stopped = true; reason = "provider non utilizzabile: " + loc.anncsuStatus().substring(OrganizationLocation.RETRY_PREFIX.length());
                break;
            }
        }
        int calls = dryRun ? 0 : budget.used(day) - usedBefore;
        LOG.info("Geolocalizzazione OPT ufficiali: {} elaborate, {} gia' concluse, {} chiamate al provider", processed, already, calls);
        return new GeoReport(dryRun, orgs.size(), processed, already, anncsuN, geoN, precise, approx, notLoc, confirm, retry, calls,
                budget.used(day), stopped, reason, byStatus, rows);
    }

    private static void tally(Map<String, Integer> by, OrganizationLocation l) {
        String k = l.needsRetry() ? "DA_RIPROVARE" : l.status().name();
        by.merge(k, 1, Integer::sum);
    }

    private Row row(Organization o, String province, OrganizationLocation l, String note) {
        String reason = l.hasPosition() && !l.needsRetry() ? (l.exact() ? "" : "posizione approssimata") : ReasonLabels.describe(l);
        return new Row(o.id(), o.name(), o.city(), province, o.address(), l.needsRetry() ? "DA_RIPROVARE" : l.status().name(), l.source().name(),
                l.level() == null ? "" : l.level().name(), l.reliability() == null ? "" : l.reliability().name(), l.exact(), reason);
    }

    /** Dry-run: what ANNCSU alone says; the provider is never called and nothing is written. */
    private Row previewRow(Organization o, String province) {
        AddressParts.Parts p = AddressParts.splitForLocation(o.address());
        String status;
        if (p.street().isBlank()) status = "INCOMPLETO";
        else {
            AddressQuery q = new AddressQuery(o.city(), province, p.street(), null, p.civic());
            AddressResolution r = p.civic().isBlank() ? anncsu.resolveStreet(q) : anncsu.resolve(q);
            status = switch (r.status()) {
                case RESOLVED -> "ANNCSU";
                case RESOLVED_STREET_LEVEL -> "ANNCSU_VIA";
                case RESOLVED_NO_COORDINATES, STREET_NOT_FOUND, CIVIC_NOT_FOUND, MUNICIPALITY_NOT_FOUND ->
                        p.civic().isBlank() ? "SERVE_PROVIDER_VIA" : "SERVE_PROVIDER";
                case AMBIGUOUS_STREET -> "AMBIGUO_SERVE_PROVIDER";
                default -> r.status().name();
            };
        }
        return new Row(o.id(), o.name(), o.city(), province, o.address(), "DA_ELABORARE", "", "", "", false, status);
    }

    /** Dry-run on the source list itself (before anything is written): what ANNCSU alone can place. */
    public GeoReport previewGeolocation(OfficialOptDataset data) {
        List<Row> rows = new ArrayList<>();
        Map<String, Integer> by = new TreeMap<>();
        for (OfficialOptRecord r : data.records()) {
            Organization o = new Organization(OfficialOptKeys.id(r), r.name(), r.address(), null, r.city(), null, null, null);
            Row row = previewRow(o, OfficialOptKeys.provinceCode(r.province()));
            rows.add(row);
            by.merge(row.reason(), 1, Integer::sum);
        }
        int anncsu = by.getOrDefault("ANNCSU", 0);
        return new GeoReport(true, rows.size(), rows.size(), 0, anncsu, 0, 0, 0, 0, 0, 0, 0, budget.used(clock.instant().atZone(ZoneOffset.UTC).toLocalDate()),
                false, null, by, rows);
    }

    /** Rows without any position (failed, ambiguous, pending retry or not yet processed). */
    public static List<Row> notLocated(GeoReport g) {
        return g.rows().stream().filter(r -> !r.status().equals("LOCATED") && !r.status().equals("LOCATED_APPROXIMATE")).toList();
    }
}
