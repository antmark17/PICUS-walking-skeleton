package it.picus.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.catalog.domain.MeasureRepository;
import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import it.picus.geocoding.api.Reliability;
import it.picus.geocoding.application.OrganizationLocationStore;
import it.picus.organizations.official.OfficialOptDataset;
import it.picus.organizations.official.OfficialOptImporter;
import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.territory.domain.OptTerritory;
import it.picus.territory.domain.TerritoryRepository;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Academic environment: fills an empty (or partially filled) database with the official OPT list and the positions
 * already computed for their public addresses. No geocoding call is made. Idempotent: rows that exist are never
 * overwritten, so running it again on a used database changes nothing.
 */
@Component
@Profile("academic")
public class AcademicDatasetLoader {
    private static final Logger LOG = LoggerFactory.getLogger(AcademicDatasetLoader.class);
    static final String OFFICIAL_LIST = "data/official-opt/opt-campania-2026-12-15.json";
    static final String POSITIONS = "data/official-opt/opt-positions-2026-12.json";

    private final OfficialOptImporter importer;
    private final OrganizationLocationStore locations;
    private final TerritoryRepository territories;
    private final MeasureRepository measures;
    private final Clock clock = Clock.systemUTC();

    public AcademicDatasetLoader(OfficialOptImporter importer, OrganizationLocationStore locations,
            TerritoryRepository territories, MeasureRepository measures) {
        this.importer = importer; this.locations = locations; this.territories = territories; this.measures = measures;
    }

    /** Before the territory sync and the operating-municipality initialisation, which then cover the imported rows. */
    @Order(0)
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        int organizations = importOrganizations();
        int positions = loadPositions();
        LOG.info("AMBIENTE ACCADEMICO: {} OPT ufficiali importate, {} esiti di posizione caricati", organizations, positions);
    }

    /** The two internal demonstration organisations have no registered town: give them a real one. */
    @Order(2)
    @EventListener(ApplicationReadyEvent.class)
    public void assignDemonstrationOrganizations() {
        assign(DemoOrganizationIds.OPT_A, "065116");
        assign(DemoOrganizationIds.OPT_B, "063049");
    }

    /** Misure del catalogo ufficiale che l'ambiente accademico non offre (restano in catalogo e nello storico). */
    static final List<UUID> NOT_OFFERED = List.of(DemoCatalogSeed.OTHER, DemoCatalogSeed.FOOD_EDUCATION,
            DemoCatalogSeed.SERVICE_ACCOMPANIMENT, DemoCatalogSeed.SERVICE_GUIDANCE, DemoCatalogSeed.FAMILY_BUDGET);

    /** Solo le misure mai modificate: una riattivazione del Banco non viene annullata al riavvio. */
    @Order(2)
    @EventListener(ApplicationReadyEvent.class)
    public void applyAcademicCatalog() {
        for (UUID id : NOT_OFFERED) {
            measures.findById(id).filter(m -> m.active() && m.version() != null && m.version() == 0)
                    .ifPresent(m -> measures.save(m.withActive(false)));
        }
    }

    private void assign(UUID organization, String code) {
        if (territories.findOptTerritory(organization).isEmpty() && territories.findMunicipality(code).isPresent()) {
            territories.saveOptTerritory(new OptTerritory(organization, code, null));
        }
    }

    int importOrganizations() {
        try (InputStream in = new ClassPathResource(OFFICIAL_LIST).getInputStream()) {
            return importer.importOrganizations(OfficialOptDataset.read(in), false).created();
        } catch (IOException e) {
            throw new UncheckedIOException("Elenco ufficiale OPT non leggibile", e);
        }
    }

    int loadPositions() {
        try (InputStream in = new ClassPathResource(POSITIONS).getInputStream()) {
            int added = 0;
            for (JsonNode row : new ObjectMapper().readTree(in).get("posizioni")) {
                UUID id = UUID.fromString(row.get("organizationId").asText());
                if (locations.find(id).isPresent()) continue;
                Double latitude = number(row, "latitude"), longitude = number(row, "longitude");
                String level = text(row, "level"), reliability = text(row, "reliability"), at = text(row, "geocodedAt");
                locations.save(new OrganizationLocation(id, row.get("fingerprint").asText(),
                        LocationStatus.valueOf(row.get("status").asText()), LocationSource.valueOf(row.get("source").asText()),
                        latitude == null ? null : new Coordinates(latitude, longitude),
                        level == null ? null : GeocodeLevel.valueOf(level),
                        reliability == null ? null : Reliability.valueOf(reliability),
                        row.get("exact").asBoolean(), number(row, "confidence"), text(row, "provinceCode"),
                        text(row, "anncsuStatus"), at == null ? null : Instant.parse(at), clock.instant(), text(row, "reason")));
                added++;
            }
            return added;
        } catch (IOException e) {
            throw new UncheckedIOException("Posizioni OPT non leggibili", e);
        }
    }

    private static String text(JsonNode row, String field) {
        JsonNode value = row.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static Double number(JsonNode row, String field) {
        JsonNode value = row.get(field);
        return value == null || value.isNull() ? null : value.asDouble();
    }
}
