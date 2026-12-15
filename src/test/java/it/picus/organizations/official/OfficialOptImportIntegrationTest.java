package it.picus.organizations.official;

import static it.picus.geocoding.GeoapifyJson.hit;
import static it.picus.geocoding.GeoapifyJson.response;
import static org.assertj.core.api.Assertions.assertThat;

import it.picus.anncsu.AnncsuFixture;
import it.picus.anncsu.infrastructure.AnncsuImporter;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import it.picus.geocoding.application.GeocodeBudget;
import it.picus.geocoding.application.OrganizationLocationStore;
import it.picus.geocoding.infrastructure.GeoapifyTransport;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Isolated in-memory H2, synthetic ANNCSU archive and simulated Geoapify: no operational data, no network, no credits. */
@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-import",
        "picus.geocoding.geoapify.api-key=chiave-di-test",
        "picus.geocoding.geoapify.daily-budget=1000"
})
@Import(OfficialOptImportIntegrationTest.FakeGeoapify.class)
class OfficialOptImportIntegrationTest {

    static final AtomicInteger CALLS = new AtomicInteger();
    static volatile Supplier<GeoapifyTransport.Response> geoapify;
    static final Path ARCHIVE;

    static {
        try {
            Path dir = Files.createTempDirectory("picus-anncsu-import");
            Path src = AnncsuFixture.standard().writeInto(dir.resolve("src"));
            ARCHIVE = dir.resolve("archive/anncsu.mv.db");
            new AnncsuImporter(s -> { }).importAll(src.resolve("indirizzarioTest20261201.zip"),
                    src.resolve("stradarioTest20261201.zip"), src.resolve("Elenco-comuni-test.xlsx"), ARCHIVE);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void archive(DynamicPropertyRegistry r) { r.add("picus.anncsu.archive-file", ARCHIVE::toString); }

    @TestConfiguration
    static class FakeGeoapify {
        @Bean @Primary
        GeoapifyTransport fakeTransport() {
            return (Map<String, String> p) -> { CALLS.incrementAndGet(); return geoapify.get(); };
        }
    }

    @Autowired OfficialOptImporter importer;
    @Autowired OrganizationRepository organizations;
    @Autowired OrganizationOriginRepository origins;
    @Autowired OrganizationLocationStore locations;
    @Autowired GeocodeBudget budget;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        CALLS.set(0);
        geoapify = () -> new GeoapifyTransport.Response(200, "{\"results\":[]}");
        jdbc.update("delete from organization_locations");
        jdbc.update("delete from organization_origins");
        jdbc.update("delete from organizations where name like 'OPT %' and name not in ('OPT A', 'OPT B')");
        jdbc.update("delete from geocode_cache");
        jdbc.update("delete from geocode_budget");
    }

    private static OfficialOptDataset dataset(OfficialOptRecord... records) {
        return new OfficialOptDataset("test", "Campania (3)", "2026-12-15", records.length, true,
                Map.of("Napoli", records.length), List.of(records), "sha");
    }

    private static OfficialOptRecord rec(String name, String address) { return new OfficialOptRecord(name, "Napoli", "Napoli", address, 1); }

    @Test
    void dryRunWritesNothing() {
        var data = dataset(rec("OPT Uno", "Via Toledo, 1"), rec("OPT Due", "Via Toledo"));
        var report = importer.importOrganizations(data, true);
        assertThat(report.created()).isEqualTo(2);
        assertThat(origins.count()).isZero();
        assertThat(organizations.findById(OfficialOptKeys.id(data.records().get(0)))).isEmpty();
        var preview = importer.previewGeolocation(data);
        assertThat(preview.byStatus()).containsEntry("ANNCSU", 1).containsEntry("ANNCSU_VIA", 1);
        assertThat(CALLS).hasValue(0);
    }

    @Test
    void importIsIdempotentAndNeverTouchesExistingOrDemoData() {
        UUID manualId = UUID.randomUUID();
        organizations.create(new Organization(manualId, "OPT Gia Presente", "Via Manuale 1", "CF123", "Napoli", null, 40, "Distribuzione"));
        var data = dataset(rec("OPT Uno", "Via Toledo, 1"), rec("OPT Gia Presente", "Via Toledo, 2"), rec("OPT Tre", ""));

        var first = importer.importOrganizations(data, false);
        assertThat(first.created()).isEqualTo(2);
        assertThat(first.skippedExistingManual()).isEqualTo(1);
        var second = importer.importOrganizations(data, false);
        assertThat(second.created()).isZero();
        assertThat(second.alreadyImported()).isEqualTo(2);

        assertThat(origins.count()).isEqualTo(2);
        Organization manual = organizations.findById(manualId).orElseThrow();
        assertThat(manual.address()).isEqualTo("Via Manuale 1");       // not overwritten
        assertThat(manual.taxCode()).isEqualTo("CF123");
        assertThat(origins.existsById(manualId)).isFalse();             // stays "not official"
        Organization imported = organizations.findById(OfficialOptKeys.id(data.records().get(0))).orElseThrow();
        assertThat(imported.taxCode()).isNull();                       // nothing invented
        assertThat(imported.facilityCode()).isNull();
        assertThat(jdbc.queryForObject("select count(*) from organizations where id = ?", Integer.class, imported.id())).isEqualTo(1);
    }

    @Test
    void geolocationUsesAnncsuFirstThenProviderAndIsResumable() {
        var data = dataset(rec("OPT Esatta", "Via Toledo, 1"),            // ANNCSU with coordinates
                rec("OPT Senza Coordinate", "Via Toledo, 7"),               // ANNCSU recognises it, no coordinates -> provider
                rec("OPT Senza Civico", "Via Toledo"),                      // street only -> approximate, provider
                rec("OPT Sconosciuta", "Via Inesistente 3"));               // nobody knows it
        importer.importOrganizations(data, false);
        geoapify = () -> new GeoapifyTransport.Response(503, "");           // provider down: nothing definitive may be stored

        var down = importer.geolocate(false);
        assertThat(down.anncsuLocated()).isEqualTo(2);       // the exact one and the street-level one
        assertThat(down.pendingRetry()).isEqualTo(2);
        assertThat(down.rows().stream().filter(r -> r.name().equals("OPT Esatta")).findFirst().orElseThrow().source()).isEqualTo("ANNCSU");

        // provider back: only the pending ones are processed, the located one is not touched
        geoapify = () -> new GeoapifyTransport.Response(200, response()
                .add(hit().street("Via Toledo").housenumber("7")).build());
        int before = CALLS.get();
        var resumed = importer.geolocate(false);
        assertThat(resumed.alreadyDone()).isEqualTo(2);
        assertThat(resumed.processed()).isEqualTo(2);
        assertThat(CALLS.get() - before).isLessThanOrEqualTo(4);

        // third run: everything is conclusive, no provider call at all
        int calls = CALLS.get();
        var third = importer.geolocate(false);
        assertThat(third.processed()).isZero();
        assertThat(third.providerCalls()).isZero();
        assertThat(CALLS).hasValue(calls);
        assertThat(third.alreadyDone()).isEqualTo(4);

        var exact = locations.find(OfficialOptKeys.id(data.records().get(0))).orElseThrow();
        assertThat(exact.source()).isEqualTo(LocationSource.ANNCSU);
        assertThat(exact.status()).isEqualTo(LocationStatus.LOCATED);
        var unknown = locations.find(OfficialOptKeys.id(data.records().get(3))).orElseThrow();
        assertThat(unknown.hasPosition()).isFalse();
        assertThat(OfficialOptImporter.notLocated(third)).extracting(OfficialOptImporter.Row::name).contains("OPT Sconosciuta");
    }

    @Test
    void streetOnlyAddressIsNeverPresentedAsExact() {
        geoapify = () -> new GeoapifyTransport.Response(200, response().add(hit().street("Via Inesistente").type("street")
                .confidence(0.95, 0.95, 0.0)).build());
        var data = dataset(rec("OPT Via", "Via Inesistente"));
        importer.importOrganizations(data, false);
        importer.geolocate(false);
        OrganizationLocation l = locations.find(OfficialOptKeys.id(data.records().get(0))).orElseThrow();
        assertThat(l.hasPosition()).isTrue();
        assertThat(l.exact()).isFalse();
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED_APPROXIMATE);
        assertThat(l.source()).isEqualTo(LocationSource.GEOAPIFY);
    }

    @Test
    void persistentBudgetSurvivesRestartAndStopsTheProvider() {
        LocalDate day = LocalDate.now(java.time.ZoneOffset.UTC);
        for (int i = 0; i < 1000; i++) assertThat(budget.tryConsume(day, 1000)).isTrue();
        assertThat(budget.tryConsume(day, 1000)).isFalse();
        assertThat(budget.used(day)).isEqualTo(1000);
        // a "restarted" application reads the same stored counter
        assertThat(jdbc.queryForObject("select calls_used from geocode_budget where usage_day = ?", Integer.class, day)).isEqualTo(1000);
        var data = dataset(rec("OPT Senza Coordinate", "Via Toledo, 7"));
        importer.importOrganizations(data, false);
        importer.geolocate(false);
        assertThat(CALLS).hasValue(0);
    }

    @Test
    void reevaluationRetriesOnlyNegativesNeverDowngradesAndStaleNegativeCacheIsAskedAgain() {
        var data = dataset(rec("OPT Esatta", "Via Toledo, 1"), rec("OPT Sconosciuta", "Via Inesistente 3"));
        importer.importOrganizations(data, false);
        importer.geolocate(false);                                           // provider answers "nothing": negative, v2 cache
        UUID exactId = OfficialOptKeys.id(data.records().get(0)), unknownId = OfficialOptKeys.id(data.records().get(1));
        var before = locations.find(exactId).orElseThrow();
        assertThat(locations.find(unknownId).orElseThrow().hasPosition()).isFalse();
        assertThat(locations.find(unknownId).orElseThrow().reason()).contains("GEOAPIFY:NOT_FOUND");

        // plain geolocate treats the negative as conclusive; reevaluate looks at it again but the cache answers: no provider call
        assertThat(importer.geolocate(false).processed()).isZero();
        int calls = CALLS.get();
        var again = importer.geolocate(false, true);
        assertThat(again.processed()).isEqualTo(1);
        assertThat(CALLS).hasValue(calls);

        // a negative made by the older algorithm (no version) is asked again, and now the provider knows the street
        jdbc.update("update geocode_cache set algo_version = null");
        geoapify = () -> new GeoapifyTransport.Response(200, response().add(hit().street("Via Inesistente").housenumber("3")).build());
        var fixed = importer.geolocate(false, true);
        assertThat(fixed.processed()).isEqualTo(1);
        assertThat(CALLS.get()).isGreaterThan(calls);
        assertThat(locations.find(unknownId).orElseThrow().hasPosition()).isTrue();
        assertThat(locations.find(exactId).orElseThrow().updatedAt()).isEqualTo(before.updatedAt());   // positive untouched

        // idempotent
        int done = CALLS.get();
        assertThat(importer.geolocate(false, true).processed()).isZero();
        assertThat(CALLS).hasValue(done);
    }

    @Test
    void reportReasonsAreNeverEmptyAndAreWrittenInPlainItalian() {
        var data = dataset(rec("OPT Sconosciuta", "Via Inesistente 3"), rec("OPT Incompleta", ""));
        importer.importOrganizations(data, false);
        var report = importer.geolocate(false);
        assertThat(report.rows()).allSatisfy(r -> assertThat(r.reason()).isNotBlank());
        assertThat(report.rows().stream().filter(r -> r.name().equals("OPT Sconosciuta")).findFirst().orElseThrow().reason())
                .contains("indirizzo non trovato");
    }
}
