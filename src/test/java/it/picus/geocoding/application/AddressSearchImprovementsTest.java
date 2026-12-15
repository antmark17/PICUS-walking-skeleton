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
import it.picus.geocoding.infrastructure.GeoapifyTransport;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

/** V36.5.4: typos, initials, civic disambiguation, street-level positions, second opinion, text search and retries. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AddressSearchImprovementsTest {

    static final String CITY = "063064";   // San Giorgio a Cremano in the fixture's municipality list

    AnncsuAddressService anncsu;
    final List<Map<String, String>> calls = new ArrayList<>();
    Supplier<GeoapifyTransport.Response> provider;
    GeoapifyGeocodingFallback fallback;
    FallbackAddressLocator locator;

    @BeforeAll
    void archive(@TempDir Path tmp) throws Exception {
        AnncsuFixture f = new AnncsuFixture();
        f.street(CITY, 10, "VIA GIUSEPPE DI VITTORIO", null).street(CITY, 11, "VIA GIOVANNI VERGA", null)
         .street(CITY, 12, "VIA GIOVANNI PASCOLI", null).street(CITY, 13, "VIA GIOVANNI PASCOLI NUOVA", null)
         .street(CITY, 14, "VIA ALDO MORO", null).street(CITY, 15, "VIA TENENTE LIGNOLA", null);
        for (int i = 1; i <= 4; i++) f.access(CITY, 10, "VIA GIUSEPPE DI VITTORIO", "" + i, "", "14,330" + i, "40,830" + i, "3");
        f.access(CITY, 11, "VIA GIOVANNI VERGA", "1", "", "14,3400", "40,8400", "3")
         .access(CITY, 11, "VIA GIOVANNI VERGA", "2", "", "14,3401", "40,8401", "3")
         .access(CITY, 12, "VIA GIOVANNI PASCOLI", "1", "", "14,3500", "40,8500", "3")
         .access(CITY, 13, "VIA GIOVANNI PASCOLI NUOVA", "1", "", "14,3600", "40,8600", "3")
         .access(CITY, 13, "VIA GIOVANNI PASCOLI NUOVA", "5", "", "14,3601", "40,8601", "3")
         .access(CITY, 14, "VIA ALDO MORO", "1", "", "14,3000", "40,8000", "3")     // a street too long to stand for one point
         .access(CITY, 14, "VIA ALDO MORO", "2", "", "14,3500", "40,8500", "3")
         .access(CITY, 14, "VIA ALDO MORO", "3", "", "14,4000", "40,9000", "3")
         .access(CITY, 15, "VIA TENENTE LIGNOLA", "22", "", "14,3700", "40,8700", "3");
        Path src = f.writeInto(tmp.resolve("src"));
        Path file = tmp.resolve("a/anncsu.mv.db");
        new AnncsuImporter(s -> { }).importAll(src.resolve("indirizzarioTest20261201.zip"), src.resolve("stradarioTest20261201.zip"),
                src.resolve("Elenco-comuni-test.xlsx"), file);
        anncsu = new AnncsuAddressService(new AnncsuArchive(true, file.toString()));
    }

    @BeforeEach
    void wire() {
        calls.clear();
        provider = () -> new GeoapifyTransport.Response(200, "{\"results\":[]}");
        fallback = new GeoapifyGeocodingFallback(p -> { calls.add(p); return provider.get(); }, new GeoapifyGeocodingFallbackTest.MemoryCache(),
                Clock.systemUTC(), true, "k", 100, Duration.ofDays(365), Duration.ofDays(30), Duration.ofMinutes(15), Duration.ofMinutes(30));
        locator = new FallbackAddressLocator(anncsu, fallback);
    }

    private LocatedAddress locate(String street, String civic) {
        return locator.locate(new AddressQuery("San Giorgio a Cremano", null, street, null, civic));
    }

    @Test
    void aTypoIsCorrectedFromAnncsuButNeverPresentedAsExact() {
        LocatedAddress l = locate("Via Giuseppe Di Vitorio", "2");
        assertThat(l.source()).isEqualTo(LocationSource.ANNCSU);
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED_APPROXIMATE);
        assertThat(l.exact()).isFalse();
        assertThat(l.message()).contains("VIA GIUSEPPE DI VITTORIO");
        assertThat(calls).isEmpty();
    }

    @Test
    void anInitialStandsForTheGivenName() {
        LocatedAddress l = locate("VIA G. DI VITTORIO", "3");
        assertThat(l.coordinates()).isNotNull();
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED_APPROXIMATE);
        assertThat(calls).isEmpty();
    }

    @Test
    void aTypoIsNotAcceptedWhenTheCivicDoesNotExistThere() {
        LocatedAddress l = locate("Via Giuseppe Di Vitorio", "99");
        assertThat(l.source()).isNotEqualTo(LocationSource.ANNCSU);
    }

    @Test
    void theCivicSettlesAnAmbiguousStreetOnlyWhenExactlyOneStreetHasIt() {
        LocatedAddress only = locate("Via Pascoli", "5");
        assertThat(only.coordinates()).isNotNull();
        assertThat(only.status()).isEqualTo(LocationStatus.LOCATED_APPROXIMATE);
        assertThat(calls).isEmpty();
        LocatedAddress both = locate("Via Pascoli", "1");
        assertThat(both.coordinates()).isNull();
        assertThat(both.status()).isEqualTo(LocationStatus.NEEDS_CONFIRMATION);
    }

    @Test
    void geoapifyIsASecondOpinionForAnAmbiguousAnncsuStreet() {
        provider = () -> new GeoapifyTransport.Response(200, response()
                .add(hit().city("San Giorgio a Cremano").county("NA", "Napoli").street("Via Pascoli").housenumber("1").at(40.85, 14.35)).build());
        LocatedAddress l = locate("Via Pascoli", "1");
        assertThat(l.source()).isEqualTo(LocationSource.GEOAPIFY);
        assertThat(l.coordinates()).isNotNull();
        assertThat(calls).hasSize(1);
    }

    @Test
    void aWellSurveyedStreetGivesAnApproximateRepresentativePointWithoutAnyCall() {
        LocatedAddress l = locator.locate(new AddressQuery("San Giorgio a Cremano", null, "Via Giuseppe Di Vittorio", null, null));
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED_APPROXIMATE);
        assertThat(l.source()).isEqualTo(LocationSource.ANNCSU);
        assertThat(l.level()).isEqualTo(GeocodeLevel.STREET);
        assertThat(l.exact()).isFalse();
        assertThat(calls).isEmpty();
    }

    @Test
    void whenTheCivicIsMissingFromAnncsuTheStreetPointIsTheLastResort() {
        LocatedAddress l = locate("Via Giuseppe Di Vittorio", "77");
        assertThat(l.status()).isEqualTo(LocationStatus.LOCATED_APPROXIMATE);
        assertThat(l.level()).isEqualTo(GeocodeLevel.STREET);
        assertThat(l.message()).contains("rappresentativa");
        assertThat(l.exact()).isFalse();
    }

    @Test
    void aStreetTooSparseOrTooLongHasNoRepresentativePoint() {
        assertThat(locator.locate(new AddressQuery("San Giorgio a Cremano", null, "Via Giovanni Verga", null, null)).coordinates()).isNull();
        assertThat(locator.locate(new AddressQuery("San Giorgio a Cremano", null, "Via Aldo Moro", null, null)).coordinates()).isNull();
    }

    @Test
    void aMunicipalityOutsideTheArchiveNeedsTheProvinceAndIsVerifiedByTheProvider() {
        provider = () -> new GeoapifyTransport.Response(200, response()
                .add(hit().city("Potenza").county("PZ", "Potenza").street("Via Appia").housenumber("134").at(40.64, 15.80)).build());
        assertThat(locator.locate(new AddressQuery("Potenza", null, "Via Appia", null, "134")).coordinates()).isNull();
        assertThat(calls).isEmpty();
        LocatedAddress l = locator.locate(new AddressQuery("Potenza", "PZ", "VIA APPIA", null, "134"));
        assertThat(l.source()).isEqualTo(LocationSource.GEOAPIFY);
        assertThat(l.coordinates()).isNotNull();
        assertThat(calls).hasSize(1);
    }

    @Test
    void aFreeTextQuestionIsAskedOnlyAfterTheStructuredOneFindsNothing() {
        fallback.withTextSearch(true);
        provider = () -> calls.size() == 1 ? new GeoapifyTransport.Response(200, "{\"results\":[]}")
                : new GeoapifyTransport.Response(200, response().add(hit().city("San Giorgio a Cremano").county("NA", "Napoli")
                        .street("Via Roma").housenumber("3").at(40.83, 14.34)).build());
        LocatedAddress l = locate("Via Roma", "3");
        assertThat(l.coordinates()).isNotNull();
        assertThat(calls).hasSize(2);
        assertThat(calls.get(0)).doesNotContainKey("text");
        assertThat(calls.get(1)).containsKey("text");
        calls.clear();
        locate("Via Roma", "3");                       // cached: no new question
        assertThat(calls).isEmpty();
    }

    @Test
    void aTemporaryFailureIsRetriedOnceAndNothingIsCachedWhenItPersists() {
        fallback.withRetries(1, 0);
        provider = () -> new GeoapifyTransport.Response(503, "");
        LocatedAddress l = locate("Via Roma", "3");
        assertThat(l.coordinates()).isNull();
        assertThat(calls).hasSize(2);                  // first attempt + one retry
        calls.clear();
        provider = () -> new GeoapifyTransport.Response(200, response().add(hit().city("San Giorgio a Cremano").county("NA", "Napoli")
                .street("Via Roma").housenumber("3")).build());
        assertThat(locate("Via Roma", "3").coordinates()).isNotNull();   // the failure was not remembered
    }

    @Test
    void theCentreOfAMunicipalityIsNeverUsedAsASeat() {
        provider = () -> new GeoapifyTransport.Response(200, response().add(hit().type("city").street("").housenumber(null)
                .city("San Giorgio a Cremano").county("NA", "Napoli").confidence(1.0, 0.0, 0.0)).build());
        LocatedAddress l = locate("Via Inesistente", "9");
        assertThat(l.coordinates()).isNull();
        assertThat(l.status()).isEqualTo(LocationStatus.NOT_LOCATED);
    }
}
