package it.picus.anncsu.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import it.picus.anncsu.AnncsuFixture;
import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.api.AddressResolution;
import it.picus.anncsu.api.CoordinatePrecision;
import it.picus.anncsu.api.MatchQuality;
import it.picus.anncsu.api.ResolutionStatus;
import it.picus.anncsu.application.AnncsuAddressService;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AnncsuImportAndSearchTest {

    Path tmp;
    Path archiveFile;
    AnncsuArchive archive;
    AnncsuAddressService service;
    AnncsuImporter.Report report;

    @BeforeAll
    void importFixture(@TempDir Path tempDir) throws Exception {
        tmp = tempDir;
        Path src = AnncsuFixture.standard().writeInto(tmp.resolve("src"));
        archiveFile = tmp.resolve("archive/anncsu.mv.db");
        report = new AnncsuImporter(s -> { }).importAll(
                src.resolve("indirizzarioTest20261201.zip"), src.resolve("stradarioTest20261201.zip"),
                src.resolve("Elenco-comuni-test.xlsx"), archiveFile);
        archive = new AnncsuArchive(true, archiveFile.toString());
        service = new AnncsuAddressService(archive);
    }

    private AddressResolution resolve(String comune, String street, String civic) {
        return service.resolve(new AddressQuery(comune, street, civic));
    }

    // ---- import -----------------------------------------------------------------------------------------------

    @Test
    void importReportCountsAndFlagsAnomalies() {
        assertThat(report.municipalities()).isEqualTo(6);
        assertThat(report.streets()).isEqualTo(16);
        assertThat(report.orphanAccesses()).isEqualTo(1);
        assertThat(report.rejectedOutliers()).isEqualTo(1);
        assertThat(report.accessesByMethod()).containsKeys(1, 3, 4, 5);
        var info = service.archiveInfo();
        assertThat(info.available()).isTrue();
        assertThat(info.datasetDate()).isEqualTo("2026-12-01");
        assertThat(info.license()).contains("BY 4.0");
        assertThat(info.attribution()).contains("ANNCSU");
    }

    @Test
    void repeatedImportDoesNotDuplicateAndLeavesNoBuildFile() throws Exception {
        Path src = tmp.resolve("src");
        Path again = tmp.resolve("again/anncsu.mv.db");
        for (int i = 0; i < 2; i++) {
            new AnncsuImporter(s -> { }).importAll(src.resolve("indirizzarioTest20261201.zip"),
                    src.resolve("stradarioTest20261201.zip"), src.resolve("Elenco-comuni-test.xlsx"), again);
        }
        // re-import over the one in use by the service, after releasing it
        archive.close();
        new AnncsuImporter(s -> { }).importAll(src.resolve("indirizzarioTest20261201.zip"),
                src.resolve("stradarioTest20261201.zip"), src.resolve("Elenco-comuni-test.xlsx"), archiveFile);
        for (Path p : new Path[] {again, archiveFile}) {
            try (Connection c = DriverManager.getConnection("jdbc:h2:file:" + AnncsuImporter.stripSuffix(p), "sa", "");
                 Statement s = c.createStatement()) {
                assertThat(scalar(s, "SELECT COUNT(*) FROM civic")).isEqualTo(report.accesses());
                assertThat(scalar(s, "SELECT COUNT(*) FROM street")).isEqualTo(report.streets());
                assertThat(scalar(s, "SELECT COUNT(*) FROM comune")).isEqualTo(report.municipalities());
                assertThat(scalar(s, "SELECT COUNT(*) - COUNT(DISTINCT access_id) FROM civic")).isZero();
            }
        }
        assertThat(archiveFile.resolveSibling("anncsu-build.mv.db")).doesNotExist();
        assertThat(service.searchMunicipalities("napoli", 5)).isNotEmpty(); // reopened transparently
    }

    private static long scalar(Statement s, String sql) throws Exception {
        try (ResultSet rs = s.executeQuery(sql)) { rs.next(); return rs.getLong(1); }
    }

    // ---- reverse ----------------------------------------------------------------------------------------------

    @Test
    void proposesTheClosestGeolocatedCivicOfTheChosenMunicipalityOnly() {
        var found = service.nearest("063049", 40.83868, 14.24861, 150).orElseThrow();
        assertThat(found.street()).isEqualTo("VIA TOLEDO");
        assertThat(found.civic()).isEqualTo("1");
        assertThat(found.distanceMeters()).isLessThan(10);
        assertThat(service.nearest("063049", 40.95, 14.60, 150)).isEmpty(); // troppo lontano: nessun indirizzo inventato
        assertThat(service.nearest("065001", 40.83868, 14.24861, 150)).isEmpty(); // altro comune
    }

    // ---- municipalities ---------------------------------------------------------------------------------------

    @Test
    void searchesMunicipalitiesWithAccentsApostrophesAndAbbreviations() {
        assertThat(service.searchMunicipalities("napol", 5)).extracting("name").containsExactly("Napoli");
        assertThat(service.searchMunicipalities("S. Giorgio a Cremano", 5)).extracting("name").containsExactly("San Giorgio a Cremano");
        assertThat(service.searchMunicipalities("Sant Agata de Goti", 5)).extracting("name").containsExactly("Sant'Agata de' Goti");
        assertThat(service.searchMunicipalities("sant'agata", 5)).extracting("istatCode").containsExactly("062065");
        assertThat(service.searchMunicipalities("Aglie", 5)).isEmpty(); // listed by ISTAT but not in the imported dataset
        assertThat(service.searchMunicipalities("zzzz", 5)).isEmpty();
        assertThat(service.searchMunicipalities("", 5)).isEmpty();
    }

    // ---- streets ----------------------------------------------------------------------------------------------

    @Test
    void searchesStreetsByMunicipality() {
        assertThat(service.searchStreets("063049", "toledo", 5)).extracting("name").containsExactly("VIA TOLEDO");
        assertThat(service.searchStreets("063049", "via mario pag", 5)).extracting("name")
                .containsExactly("VIA MARIO PAGANO", "VIA MARIO PAGANO PRIMO");
        assertThat(service.searchStreets("063049", "S. Antonio Abate", 5)).extracting("name").containsExactly("VIA SANT'ANTONIO ABATE");
        assertThat(service.searchStreets("063049", "piazza michele daste", 5)).extracting("name").containsExactly("PIAZZA MICHELE D'ASTE");
        assertThat(service.searchStreets("063049", "libertà", 5)).extracting("name").containsExactly("VIA DELLA LIBERTÀ");
        assertThat(service.searchStreets("063049", "c.so umberto", 5)).extracting("name").containsExactly("CORSO UMBERTO I");
        assertThat(service.searchStreets("063049", "inesistente", 5)).isEmpty();
        assertThat(service.searchStreets("065001", "toledo", 5)).isEmpty(); // other municipality's street
    }

    @Test
    void searchesCivicsInNumericOrder() {
        var civics = service.searchCivics("063049", 1, "", 50);
        assertThat(civics).extracting("label").containsExactly("SNC", "1", "2", "3", "5", "7", "9", "12/A", "12/B", "14/BIS");
        assertThat(service.searchCivics("063049", 1, "12", 50)).extracting("label").containsExactly("12/A", "12/B");
        assertThat(service.searchCivics("063049", 1, "1", 50)).extracting("label").containsExactly("1", "12/A", "12/B", "14/BIS".startsWith("1") ? "14/BIS" : "");
    }

    // ---- resolution -------------------------------------------------------------------------------------------

    @Test
    void resolvesExactAddressWithCoordinatesAndPrecision() {
        AddressResolution r = resolve("Napoli", "Via Toledo", "1");
        assertThat(r.status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(r.streetMatch()).isEqualTo(MatchQuality.EXACT);
        assertThat(r.point().latitude()).isEqualTo(40.8387);
        assertThat(r.point().longitude()).isEqualTo(14.2486);
        assertThat(r.point().precision()).isEqualTo(CoordinatePrecision.SURVEYED_UNDER_5M);
        assertThat(r.fallbackSuggested()).isFalse();
        assertThat(r.municipality().provinceCode()).isEqualTo("NA");
    }

    @Test
    void resolvesWithNormalisationAndOmittedStreetType() {
        assertThat(resolve("napoli", "toledo", "2").status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(resolve("napoli", "toledo", "2").streetMatch()).isEqualTo(MatchQuality.TYPE_OMITTED);
        AddressResolution r = resolve("NAPOLI", "Piazza Michele Daste", "2");
        assertThat(r.status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(r.streetMatch()).isEqualTo(MatchQuality.NORMALIZED);
        assertThat(resolve("Napoli", "Via della Liberta", "33").status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(resolve("Napoli", "V. Toledo", "3").status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(resolve("Napoli", "Via S. Giovanni a Teduccio", "8").status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(resolve("Sant'Agata de' Goti", "via d'aste", "6").status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(resolve("Sant Agata de Goti", "via d aste", "6").status()).isEqualTo(ResolutionStatus.RESOLVED);
    }

    @Test
    void picksTheMostPreciseOfSeveralAccesses() {
        AddressResolution r = resolve("Napoli", "Via Toledo", "5");
        assertThat(r.status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(r.point().precision()).isEqualTo(CoordinatePrecision.SURVEYED_UNDER_5M);
        assertThat(r.point().latitude()).isEqualTo(40.8391);
        assertThat(r.alternativeAccesses()).isEqualTo(1);
    }

    @Test
    void handlesCivicLettersExponentsAndSnc() {
        assertThat(resolve("Napoli", "Via Toledo", "12/A").point().latitude()).isEqualTo(40.8395);
        assertThat(resolve("Napoli", "Via Toledo", "12b").point().latitude()).isEqualTo(40.8396);
        assertThat(resolve("Napoli", "Via Toledo", "14 bis").point().precision()).isEqualTo(CoordinatePrecision.PORTAL_AUTOMATIC);
        assertThat(resolve("Napoli", "Via Toledo", "snc").point().latitude()).isEqualTo(40.8398);
        AddressResolution bare = resolve("Napoli", "Via Toledo", "12");
        assertThat(bare.status()).isEqualTo(ResolutionStatus.AMBIGUOUS_CIVIC);
        assertThat(bare.civicCandidates()).extracting("label").containsExactly("12/A", "12/B");
        assertThat(bare.point()).isNull();
        assertThat(resolve("Napoli", "Via Toledo", "12/C").status()).isEqualTo(ResolutionStatus.CIVIC_NOT_FOUND);
    }

    @Test
    void addressesWithoutReliableCoordinatesAreRecognisedButNeverGeolocated() {
        AddressResolution none = resolve("Napoli", "Via Toledo", "7");
        assertThat(none.status()).isEqualTo(ResolutionStatus.RESOLVED_NO_COORDINATES);
        assertThat(none.point()).isNull();
        assertThat(none.fallbackSuggested()).isTrue();
        assertThat(none.street().name()).isEqualTo("VIA TOLEDO");

        AddressResolution outlier = resolve("Napoli", "Via Toledo", "9");
        assertThat(outlier.status()).isEqualTo(ResolutionStatus.RESOLVED_NO_COORDINATES);
        assertThat(outlier.point()).isNull();

        AddressResolution noCoordsMunicipality = resolve("Acerno", "Via Duomo", "2");
        assertThat(noCoordsMunicipality.status()).isEqualTo(ResolutionStatus.RESOLVED_NO_COORDINATES);
        assertThat(noCoordsMunicipality.fallbackSuggested()).isTrue();
    }

    @Test
    void ambiguousStreetsAreNeverGuessed() {
        AddressResolution r = resolve("Napoli", "Via Roma", "10");
        assertThat(r.status()).isEqualTo(ResolutionStatus.AMBIGUOUS_STREET);
        assertThat(r.streetCandidates()).extracting("locality").containsExactlyInAnyOrder("SCAMPIA", "POSILLIPO");
        assertThat(r.point()).isNull();
        AddressResolution withLocality = service.resolve(new AddressQuery("Napoli", null, "Via Roma", "Posillipo", "10"));
        assertThat(withLocality.status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(withLocality.point().longitude()).isEqualTo(14.2000);
        // partial match only: offered, not resolved
        AddressResolution partial = resolve("Napoli", "Via Mario", "1");
        assertThat(partial.status()).isEqualTo(ResolutionStatus.AMBIGUOUS_STREET);
        assertThat(partial.streetMatch()).isEqualTo(MatchQuality.PARTIAL);
        assertThat(resolve("Napoli", "Via Mario Pagano", "1").status()).isEqualTo(ResolutionStatus.RESOLVED); // exact wins over longer name
    }

    @Test
    void ambiguousMunicipalitiesNeedAProvince() {
        AddressResolution r = resolve("Santa Paolina", "Via Roma", "1");
        assertThat(r.status()).isEqualTo(ResolutionStatus.AMBIGUOUS_MUNICIPALITY);
        assertThat(r.municipalityCandidates()).extracting("provinceCode").containsExactlyInAnyOrder("AV", "CE");
        AddressResolution ok = service.resolve(new AddressQuery("Santa Paolina", "CE", "Via Roma", null, "1"));
        assertThat(ok.status()).isEqualTo(ResolutionStatus.RESOLVED);
        assertThat(ok.point().latitude()).isEqualTo(41.1);
    }

    @Test
    void unknownAndInvalidInput() {
        assertThat(resolve("Atlantide", "Via Roma", "1").status()).isEqualTo(ResolutionStatus.MUNICIPALITY_NOT_FOUND);
        AddressResolution noStreet = resolve("Napoli", "Via Inesistente", "1");
        assertThat(noStreet.status()).isEqualTo(ResolutionStatus.STREET_NOT_FOUND);
        assertThat(noStreet.fallbackSuggested()).isTrue();
        assertThat(resolve("Napoli", "Via Toledo", "999").status()).isEqualTo(ResolutionStatus.CIVIC_NOT_FOUND);
        assertThat(resolve("", "Via Toledo", "1").status()).isEqualTo(ResolutionStatus.INVALID_INPUT);
        assertThat(resolve("Napoli", "Via Toledo", "boh").status()).isEqualTo(ResolutionStatus.INVALID_INPUT);
        assertThat(service.resolve(null).status()).isEqualTo(ResolutionStatus.INVALID_INPUT);
    }

    @Test
    void missingArchiveDegradesGracefully() {
        AnncsuArchive missing = new AnncsuArchive(true, tmp.resolve("nowhere/anncsu.mv.db").toString());
        AnncsuAddressService s = new AnncsuAddressService(missing);
        assertThat(s.archiveInfo().available()).isFalse();
        assertThat(s.searchMunicipalities("napoli", 5)).isEmpty();
        assertThat(s.resolve(new AddressQuery("Napoli", "Via Toledo", "1")).status()).isEqualTo(ResolutionStatus.ARCHIVE_UNAVAILABLE);
        AnncsuArchive disabled = new AnncsuArchive(false, archiveFile.toString());
        assertThat(disabled.isAvailable()).isFalse();
    }
}
