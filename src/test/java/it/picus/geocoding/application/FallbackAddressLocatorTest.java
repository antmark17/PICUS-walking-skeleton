package it.picus.geocoding.application;

import static it.picus.geocoding.GeoapifyJson.hit;
import static it.picus.geocoding.GeoapifyJson.response;
import static org.assertj.core.api.Assertions.assertThat;

import it.picus.anncsu.AnncsuFixture;
import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.application.AnncsuAddressService;
import it.picus.anncsu.infrastructure.AnncsuArchive;
import it.picus.anncsu.infrastructure.AnncsuImporter;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.LocatedAddress;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.Reliability;
import it.picus.geocoding.infrastructure.GeoapifyTransport;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

/** Real ANNCSU service over the synthetic fixture + Geoapify fallback over canned responses. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FallbackAddressLocatorTest {

    AnncsuAddressService anncsu;
    final List<Map<String, String>> calls = new ArrayList<>();
    String body;
    FallbackAddressLocator locator;

    @BeforeAll
    void importFixture(@TempDir Path tmp) throws Exception {
        Path src = AnncsuFixture.standard().writeInto(tmp.resolve("src"));
        Path file = tmp.resolve("a/anncsu.mv.db");
        new AnncsuImporter(s -> { }).importAll(src.resolve("indirizzarioTest20261201.zip"), src.resolve("stradarioTest20261201.zip"),
                src.resolve("Elenco-comuni-test.xlsx"), file);
        anncsu = new AnncsuAddressService(new AnncsuArchive(true, file.toString()));
    }

    private GeoapifyGeocodingFallback fallback(GeoapifyTransport t, String key) {
        return new GeoapifyGeocodingFallback(t, new GeoapifyGeocodingFallbackTest.MemoryCache(), Clock.systemUTC(), true, key, 100,
                Duration.ofDays(365), Duration.ofDays(30), Duration.ofMinutes(15), Duration.ofMinutes(30));
    }

    @BeforeEach
    void wire() {
        calls.clear();
        body = response().add(hit().street("Via Toledo").housenumber("7")).build();
        locator = new FallbackAddressLocator(anncsu, fallback(p -> { calls.add(p); return new GeoapifyTransport.Response(200, body); }, "k"));
    }

    @Test
    void anncsuIsPrimaryAndGeoapifyIsNotCalledWhenCoordinatesExist() {
        LocatedAddress l = locator.locate(new AddressQuery("Napoli", "Via Toledo", "1"));
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED);
        assertThat(l.source()).isEqualTo(LocationSource.ANNCSU);
        assertThat(l.level()).isEqualTo(GeocodeLevel.BUILDING);
        assertThat(l.reliability()).isEqualTo(Reliability.HIGH);
        assertThat(l.exact()).isTrue();
        assertThat(l.coordinates().latitude()).isEqualTo(40.8387);
        assertThat(l.fallback()).isNull();
        assertThat(calls).isEmpty();
    }

    @Test
    void anncsuPortalAutomaticCoordinatesAreNotPresentedAsExact() {
        LocatedAddress l = locator.locate(new AddressQuery("Napoli", "Via Toledo", "14 bis"));
        assertThat(l.source()).isEqualTo(LocationSource.ANNCSU);
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED_APPROXIMATE);
        assertThat(l.exact()).isFalse();
        assertThat(calls).isEmpty();
    }

    @Test
    void fallbackIsUsedWhenAnncsuKnowsTheAddressButHasNoCoordinates() {
        LocatedAddress l = locator.locate(new AddressQuery("napoli", "toledo", "7"));
        assertThat(calls).hasSize(1);
        assertThat(calls.get(0)).containsEntry("street", "VIA TOLEDO").containsEntry("city", "Napoli").containsEntry("housenumber", "7");
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED);
        assertThat(l.source()).isEqualTo(LocationSource.GEOAPIFY);
        assertThat(l.exact()).isTrue();
        assertThat(l.geocodedAt()).isNotNull();
        assertThat(l.anncsu().status().name()).isEqualTo("RESOLVED_NO_COORDINATES");
    }

    @Test
    void implausibleAnncsuPositionTriggersTheFallbackToo() {
        body = response().add(hit().street("Via Toledo").housenumber("9")).build();
        assertThat(locator.locate(new AddressQuery("Napoli", "Via Toledo", "9")).source()).isEqualTo(LocationSource.GEOAPIFY);
    }

    @Test
    void fallbackIsUsedForAddressesAbsentFromAnncsu() {
        body = response().add(hit().street("Via Toledo").housenumber("999")).build();
        LocatedAddress l = locator.locate(new AddressQuery("Napoli", "Via Toledo", "999"));
        assertThat(calls).hasSize(1);
        assertThat(l.source()).isEqualTo(LocationSource.GEOAPIFY);
        assertThat(l.anncsu().status().name()).isEqualTo("CIVIC_NOT_FOUND");
    }

    @Test
    void streetLevelAnswerIsApproximate() {
        body = response().add(hit().street("Via Toledo").type("street").housenumber(null).confidence(0.95, 0.95, 0)).build();
        LocatedAddress l = locator.locate(new AddressQuery("Napoli", "Via Toledo", "7"));
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED_APPROXIMATE);
        assertThat(l.level()).isEqualTo(GeocodeLevel.STREET);
        assertThat(l.exact()).isFalse();
    }

    @Test
    void ambiguousStreetGetsAProviderSecondOpinionButStaysUnconfirmedWhenItFindsNothing() {
        body = "{\"results\":[]}";
        LocatedAddress amb = locator.locate(new AddressQuery("Napoli", "Via Roma", "10"));
        assertThat(amb.status()).isEqualTo(LocationStatus.NEEDS_CONFIRMATION);
        assertThat(amb.coordinates()).isNull();
        assertThat(calls).hasSize(1);
        calls.clear();
        assertThat(locator.locate(new AddressQuery("Napoli", "Via Toledo", "12")).status()).isEqualTo(LocationStatus.NEEDS_CONFIRMATION);
        assertThat(locator.locate(new AddressQuery("Atlantide", "Via Roma", "1")).status()).isEqualTo(LocationStatus.NOT_LOCATED);
        assertThat(locator.locate(new AddressQuery("", "Via Roma", "1")).status()).isEqualTo(LocationStatus.NOT_LOCATED);
        assertThat(calls).isEmpty();
    }

    @Test
    void providerFailureLeavesAnUnlocatedButDiagnosedResult() {
        var l = new FallbackAddressLocator(anncsu, fallback(p -> new GeoapifyTransport.Response(503, ""), "k"))
                .locate(new AddressQuery("Napoli", "Via Toledo", "7"));
        assertThat(l.status()).isEqualTo(LocationStatus.NOT_LOCATED);
        assertThat(l.coordinates()).isNull();
        assertThat(l.fallback().status().name()).isEqualTo("UNAVAILABLE");
        assertThat(l.anncsu().status().name()).isEqualTo("RESOLVED_NO_COORDINATES");
    }

    @Test
    void withoutApiKeyTheSystemStillAnswersFromAnncsu() {
        var inactive = new FallbackAddressLocator(anncsu, fallback(p -> { throw new AssertionError("must not be called"); }, ""));
        assertThat(inactive.locate(new AddressQuery("Napoli", "Via Toledo", "1")).status()).isEqualTo(LocationStatus.LOCATED);
        LocatedAddress none = inactive.locate(new AddressQuery("Napoli", "Via Toledo", "7"));
        assertThat(none.status()).isEqualTo(LocationStatus.NOT_LOCATED);
        assertThat(none.fallback().status().name()).isEqualTo("API_KEY_MISSING");
    }
}
