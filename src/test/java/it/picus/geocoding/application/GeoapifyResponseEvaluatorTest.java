package it.picus.geocoding.application;

import static it.picus.geocoding.GeoapifyJson.hit;
import static it.picus.geocoding.GeoapifyJson.response;
import static org.assertj.core.api.Assertions.assertThat;

import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.GeocodingRequest;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.api.GeocodingStatus;
import it.picus.geocoding.api.Reliability;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class GeoapifyResponseEvaluatorTest {
    static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    final GeoapifyResponseEvaluator ev = new GeoapifyResponseEvaluator();
    final GeocodingRequest toledo12 = new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", "12");

    private GeocodingResult eval(String json) { return ev.evaluate(json, toledo12, NOW); }

    @Test
    void highConfidenceBuildingIsFoundAndHigh() {
        GeocodingResult r = eval(response().add(hit()).build());
        assertThat(r.status()).isEqualTo(GeocodingStatus.FOUND);
        assertThat(r.level()).isEqualTo(GeocodeLevel.BUILDING);
        assertThat(r.reliability()).isEqualTo(Reliability.HIGH);
        assertThat(r.coordinates().latitude()).isEqualTo(40.8481);
        assertThat(r.provinceVerified()).isTrue();
        assertThat(r.geocodedAt()).isEqualTo(NOW);
        assertThat(r.attribution()).contains("OpenStreetMap").contains("Geoapify");
    }

    @Test
    void mediumConfidenceBuildingIsMedium() {
        GeocodingResult r = eval(response().add(hit().confidence(0.8, 0.9, 0.8)).build());
        assertThat(r.status()).isEqualTo(GeocodingStatus.FOUND);
        assertThat(r.reliability()).isEqualTo(Reliability.MEDIUM);
    }

    @Test
    void lowConfidenceIsNotUsed() {
        GeocodingResult r = eval(response().add(hit().confidence(0.6, 0.9, 0.5)).build());
        assertThat(r.status()).isEqualTo(GeocodingStatus.LOW_CONFIDENCE);
        assertThat(r.coordinates()).isNull();
    }

    @Test
    void missingConfidenceIsTreatedAsUnreliable() {
        String json = "{\"results\":[{\"country_code\":\"it\",\"city\":\"Napoli\",\"county_code\":\"NA\",\"street\":\"Via Toledo\","
                + "\"housenumber\":\"12\",\"lat\":40.84,\"lon\":14.25,\"result_type\":\"building\"}]}";
        assertThat(eval(json).status()).isEqualTo(GeocodingStatus.LOW_CONFIDENCE);
    }

    @Test
    void wrongMunicipalityProvinceOrCountryIsRejected() {
        assertThat(eval(response().add(hit().city("Roma")).build()).status()).isEqualTo(GeocodingStatus.REJECTED);
        assertThat(eval(response().add(hit().county("RM", "Roma")).build()).status()).isEqualTo(GeocodingStatus.REJECTED);
        assertThat(eval(response().add(hit().country("fr")).build()).status()).isEqualTo(GeocodingStatus.REJECTED);
        assertThat(eval(response().add(hit().at(48.85, 2.35)).build()).status()).isEqualTo(GeocodingStatus.REJECTED);
    }

    @Test
    void wrongStreetOrHouseNumberIsRejectedForBuildings() {
        assertThat(eval(response().add(hit().street("Via Chiaia")).build()).status()).isEqualTo(GeocodingStatus.REJECTED);
        assertThat(eval(response().add(hit().housenumber("14")).build()).status()).isEqualTo(GeocodingStatus.REJECTED);
        assertThat(eval(response().add(hit().housenumber("12A")).build()).status()).isEqualTo(GeocodingStatus.REJECTED);
    }

    @Test
    void equivalentSpellingsAreAccepted() {
        GeocodingRequest r = new GeocodingRequest("Sant'Agata de' Goti", "BN", "Benevento", "Via S. Antonio", "12A");
        String json = response().add(hit().city("Sant'Agata de' Goti").county("BN", "Benevento").street("Via Sant'Antonio").housenumber("12/A")).build();
        assertThat(ev.evaluate(json, r, NOW).status()).isEqualTo(GeocodingStatus.FOUND);
    }

    @Test
    void provinceMatchedByNameWhenCodeIsAbsentAndUnverifiableCapsReliability() {
        String byName = response().add(hit().county("", "Città Metropolitana di Napoli")).build();
        assertThat(eval(byName).provinceVerified()).isTrue();
        GeocodingResult unverified = eval(response().add(hit().noCounty()).build());
        assertThat(unverified.status()).isEqualTo(GeocodingStatus.FOUND);
        assertThat(unverified.provinceVerified()).isFalse();
        assertThat(unverified.reliability()).isEqualTo(Reliability.MEDIUM);
    }

    @Test
    void streetAndMunicipalityLevelResultsAreApproximateNeverBuilding() {
        GeocodingRequest noNumber = new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", "12");
        GeocodingResult street = ev.evaluate(response().add(hit().type("street").housenumber(null).confidence(0.95, 0.95, 0.0)).build(), noNumber, NOW);
        assertThat(street.status()).isEqualTo(GeocodingStatus.FOUND);
        assertThat(street.level()).isEqualTo(GeocodeLevel.STREET);
        assertThat(street.reliability()).isEqualTo(Reliability.MEDIUM);
        assertThat(street.message()).contains("approssimata");

        GeocodingResult weak = ev.evaluate(response().add(hit().type("street").housenumber(null).confidence(0.75, 0.75, 0.0)).build(), noNumber, NOW);
        assertThat(weak.reliability()).isEqualTo(Reliability.LOW);

        GeocodingResult city = ev.evaluate(response().add(hit().type("city").street("").housenumber(null).confidence(0.95, 0.0, 0.0)).build(), noNumber, NOW);
        // the centre of a municipality is never accepted as the seat of an organisation, however confident the provider is
        assertThat(city.status()).isEqualTo(GeocodingStatus.LOW_CONFIDENCE);
        assertThat(city.found()).isFalse();
        assertThat(city.message()).contains("centro del comune");
    }

    @Test
    void segmentsOfTheSameStreetGiveARepresentativeApproximatePointOnlyWhenClose() {
        GeocodingRequest r = new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", null);
        String close = response().add(hit().type("street").housenumber(null).at(40.8400, 14.2500).confidence(1.0, 1.0, 0.0))
                .add(hit().type("street").housenumber(null).at(40.8420, 14.2510).confidence(1.0, 1.0, 0.0)).build();
        GeocodingResult found = ev.evaluate(close, r, NOW);
        assertThat(found.status()).isEqualTo(GeocodingStatus.FOUND);
        assertThat(found.level()).isEqualTo(GeocodeLevel.STREET);
        assertThat(found.message()).contains("rappresentativa");
        String far = response().add(hit().type("street").housenumber(null).at(40.8400, 14.2500).confidence(1.0, 1.0, 0.0))
                .add(hit().type("street").housenumber(null).at(40.9400, 14.3500).confidence(1.0, 1.0, 0.0)).build();
        assertThat(ev.evaluate(far, r, NOW).status()).isEqualTo(GeocodingStatus.AMBIGUOUS);
    }

    @Test
    void rejectionsSayWhichFactsDisagreed() {
        GeocodingRequest r = new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", "12");
        GeocodingResult g = ev.evaluate(response().add(hit().street("Via Altra").housenumber("12")).build(), r, NOW);
        assertThat(g.status()).isEqualTo(GeocodingStatus.REJECTED);
        assertThat(g.message()).contains("strada diversa (1)");
        assertThat(ev.evaluate(response().add(hit().city("Salerno")).build(), r, NOW).message()).contains("comune diverso");
    }

    @Test
    void initialsAndTyposInTheRequestedStreetStillMatchTheProviderName() {
        GeocodingRequest r = new GeocodingRequest("San Marco Evangelista", "CE", "Caserta", "VIA G. DI VITTORIO", "50");
        GeocodingResult g = ev.evaluate(response().add(hit().city("San Marco Evangelista").county("CE", "Caserta")
                .street("Via Giuseppe Di Vittorio").housenumber("50")).build(), r, NOW);
        assertThat(g.status()).isEqualTo(GeocodingStatus.FOUND);
    }

    @Test
    void buildingBeatsStreetWhenBothPresent() {
        String json = response().add(hit().type("street").housenumber(null).at(40.0, 14.0)).add(hit()).build();
        assertThat(eval(json).level()).isEqualTo(GeocodeLevel.BUILDING);
    }

    @Test
    void distantEquallyGoodCandidatesAreAmbiguous() {
        String json = response().add(hit().at(40.8481, 14.2497)).add(hit().at(40.9000, 14.3000).confidence(0.95, 0.95, 0.95)).build();
        GeocodingResult r = eval(json);
        assertThat(r.status()).isEqualTo(GeocodingStatus.AMBIGUOUS);
        assertThat(r.coordinates()).isNull();
        // near-duplicates (same building) are not ambiguous
        assertThat(eval(response().add(hit()).add(hit().at(40.84815, 14.24975)).build()).status()).isEqualTo(GeocodingStatus.FOUND);
    }

    @Test
    void emptyAndMalformedAnswers() {
        assertThat(eval("{\"results\":[]}").status()).isEqualTo(GeocodingStatus.NOT_FOUND);
        assertThat(eval("not json").status()).isEqualTo(GeocodingStatus.UNAVAILABLE);
        assertThat(eval("{}").status()).isEqualTo(GeocodingStatus.NOT_FOUND);
    }

    @Test
    void requestWithoutNumberNeverYieldsBuilding() {
        GeocodingRequest noNumber = new GeocodingRequest("Napoli", "NA", "Napoli", "Via Toledo", null);
        assertThat(ev.evaluate(response().add(hit()).build(), noNumber, NOW).status()).isEqualTo(GeocodingStatus.REJECTED);
    }

    @Test
    void aMissingGivenNameOrATransposedLetterStillMatchesButADifferentStreetDoesNot() {
        GeocodingRequest r = new GeocodingRequest("Angri", "SA", "Salerno", "VIA MARCONO", "32");
        assertThat(ev.evaluate(response().add(hit().city("Angri").county("SA", "Salerno").street("Via Guglielmo Marconi").housenumber("32")).build(), r, NOW).status())
                .isEqualTo(GeocodingStatus.FOUND);
        assertThat(ev.evaluate(response().add(hit().city("Angri").county("SA", "Salerno").street("Via Garibaldi").housenumber("32")).build(), r, NOW).status())
                .isEqualTo(GeocodingStatus.REJECTED);
    }
}
