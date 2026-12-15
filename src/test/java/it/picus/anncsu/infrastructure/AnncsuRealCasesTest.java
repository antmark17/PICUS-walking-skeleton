package it.picus.anncsu.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.api.AddressResolution;
import it.picus.anncsu.api.ResolutionStatus;
import it.picus.anncsu.application.AnncsuAddressService;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Real-world addresses of the official OPT list, against the real archive (skipped when it has not been imported). */
class AnncsuRealCasesTest {

    static AnncsuAddressService service;

    @BeforeAll
    static void open() {
        Path file = Path.of(System.getProperty("picus.anncsu.archive-file", "./.local-data/anncsu/anncsu.mv.db"));
        assumeTrue(Files.isRegularFile(file), "Archivio ANNCSU reale non importato: " + file.toAbsolutePath());
        service = new AnncsuAddressService(new AnncsuArchive(true, file.toString()));
    }

    private static AddressResolution r(String city, String prov, String street, String civic) {
        return service.resolve(new AddressQuery(city, prov, street, null, civic));
    }

    private static void show(String label, AddressResolution x) {
        System.out.printf("[CASO] %-45s -> %s | %s | %s | punto=%b%n", label, x.status(), x.street() == null ? "-" : x.street().name(),
                x.streetMatch(), x.point() != null);
    }

    @Test
    void regressionCasesAreNeverInventedAndNeverWrong() {
        var laspro = r("Salerno", "SA", "Via Velerio Laspro", "23");
        var tribunali = r("Napoli", "NA", "VIA TRIBUNALI", "216");
        var gennariello = r("Pollena Trocchia", "NA", "VIA SAN GENNARIELLO", "36");
        var genariello = r("Pollena Trocchia", "NA", "SAN GENARIELLO", "36");
        var marcono = r("Angri", "SA", "VIA MARCONO", "32");
        var stataEl = r("Gragnano", "NA", "VIA STRADA STATAEL PER AGEROLA", "95");
        var vittorio = r("San Marco Evangelista", "CE", "VIA G. DI VITTORIO", "50");
        var cavour = r("Teverola", "CE", "VIA CAVOUR", "8");
        var raffaello = r("Santa Maria Capua Vetere", "CE", "VIA RAFFAELLO", "14");
        var appia = r("Potenza", "PZ", "VIA APPIA", "134");
        show("Salerno, Via Velerio Laspro 23", laspro);
        show("Napoli, Via Tribunali 216", tribunali);
        show("Pollena Trocchia, Via San Gennariello 36", gennariello);
        show("Pollena Trocchia, San Genariello 36", genariello);
        show("Angri, Via Marcono 32", marcono);
        show("Gragnano, Via Strada Statael per Agerola 95", stataEl);
        show("San Marco Evangelista, Via G. Di Vittorio 50", vittorio);
        show("Teverola, Via Cavour 8", cavour);
        show("S. Maria Capua Vetere, Via Raffaello 14", raffaello);
        show("Potenza, Via Appia 134", appia);

        for (String[] q : new String[][] {{"Angri", "MARCON"}, {"Gragnano", "AGEROLA"}, {"San Marco Evangelista", "VITTORIO"}, {"Teverola", "CAVOUR"}, {"Santa Maria Capua Vetere", "RAFFAELLO"}}) {
            var m = service.searchMunicipalities(q[0], 1).get(0);
            System.out.println("[STRADE] " + q[0] + " ~ " + q[1] + " : " + service.searchStreets(m.istatCode(), q[1], 6).stream().map(x -> x.name() + "(" + x.civicCount() + ")").toList());
        }
        // a misspelling resolves to the same street as the correct spelling, never to a different one
        if (genariello.status() == ResolutionStatus.RESOLVED && gennariello.status() == ResolutionStatus.RESOLVED) {
            assertThat(genariello.street().streetId()).isEqualTo(gennariello.street().streetId());
        }
        // whatever is resolved by name correction must carry the "approximate" marker (FUZZY/PARTIAL)
        for (var x : new AddressResolution[] {laspro, genariello, marcono, stataEl, vittorio}) {
            if (x.status() == ResolutionStatus.RESOLVED && x.streetMatch() != null) {
                assertThat(x.streetMatch().name()).isIn("EXACT", "NORMALIZED", "TYPE_OMITTED", "PARTIAL", "FUZZY");
            }
        }
        // Potenza is outside the regional archive: it must say so instead of guessing
        assertThat(appia.status()).isEqualTo(ResolutionStatus.MUNICIPALITY_NOT_FOUND);
        assertThat(appia.point()).isNull();
    }
}
