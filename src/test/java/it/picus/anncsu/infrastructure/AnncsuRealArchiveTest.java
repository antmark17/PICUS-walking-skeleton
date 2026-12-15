package it.picus.anncsu.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.api.AddressResolution;
import it.picus.anncsu.api.ResolutionStatus;
import it.picus.anncsu.application.AnncsuAddressService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Runs against the real archive built by the importer ({@code ./.local-data/anncsu/anncsu.mv.db}, or the
 * path in {@code -Dpicus.anncsu.archive-file}). Skipped automatically when the archive has not been imported,
 * so the normal build stays independent of the (large, uncommitted) dataset.
 */
class AnncsuRealArchiveTest {

    static AnncsuAddressService service;
    static AnncsuArchive archive;

    @BeforeAll
    static void open() {
        Path file = Path.of(System.getProperty("picus.anncsu.archive-file", "./.local-data/anncsu/anncsu.mv.db"));
        assumeTrue(Files.isRegularFile(file), "Archivio ANNCSU reale non importato: " + file.toAbsolutePath());
        archive = new AnncsuArchive(true, file.toString());
        service = new AnncsuAddressService(archive);
    }

    @Test
    void archiveMetadataAndCoverage() {
        var info = service.archiveInfo();
        System.out.printf("[ANNCSU] dataset=%s comuni=%d strade=%d accessi=%d conCoordinate=%d (%.1f%%)%n", info.datasetDate(),
                info.municipalities(), info.streets(), info.civicAccesses(), info.accessesWithCoordinates(),
                100.0 * info.accessesWithCoordinates() / info.civicAccesses());
        assertThat(info.municipalities()).isEqualTo(550);
        assertThat(info.civicAccesses()).isGreaterThan(2_000_000);
        long noCoordMunicipalities = archive.template().queryForObject(
                "SELECT COUNT(*) FROM (SELECT istat FROM civic GROUP BY istat HAVING MAX(coord_flag) < 1)", Long.class);
        System.out.println("[ANNCSU] comuni senza alcuna coordinata: " + noCoordMunicipalities);
        for (String istat : new String[] {"063049", "065116", "061022", "064008", "062008"}) {
            archive.template().query("SELECT m.name, COUNT(*), SUM(CASE WHEN c.coord_flag = 1 THEN 1 ELSE 0 END) FROM civic c "
                    + "JOIN comune m ON m.istat = c.istat WHERE c.istat = ? GROUP BY m.name",
                    rs -> { System.out.printf("[ANNCSU]   capoluogo %s: %d accessi, %d con coordinate (%.1f%%)%n", rs.getString(1),
                            rs.getLong(2), rs.getLong(3), 100.0 * rs.getLong(3) / rs.getLong(2)); }, istat);
        }
        archive.template().query("SELECT c.province_sigla, COUNT(*), SUM(CASE WHEN x.cov = 0 THEN 1 ELSE 0 END) FROM comune c JOIN "
                + "(SELECT istat, MAX(coord_flag) cov FROM civic GROUP BY istat) x ON x.istat = c.istat GROUP BY c.province_sigla ORDER BY 1",
                rs -> { System.out.printf("[ANNCSU]   %s: %d comuni, %d senza coordinate%n", rs.getString(1), rs.getLong(2), rs.getLong(3)); });
    }

    @Test
    void realAddressesResolve() {
        String napoli = service.searchMunicipalities("Napoli", 3).get(0).istatCode();
        assertThat(napoli).isEqualTo("063049");
        var toledo = service.searchStreets(napoli, "via toledo", 3);
        assertThat(toledo).isNotEmpty();
        var civics = service.searchCivics(napoli, toledo.get(0).streetId(), "", 5);
        System.out.println("[ANNCSU] Via Toledo, primi civici: " + civics);
        AddressResolution r = service.resolve(new AddressQuery("Napoli", "Via Toledo", civics.get(0).label()));
        System.out.println("[ANNCSU] " + r);
        assertThat(r.status()).isIn(ResolutionStatus.RESOLVED, ResolutionStatus.RESOLVED_NO_COORDINATES);
        // every returned position lies inside Campania's rough bounding box
        archive.template().query("SELECT MIN(lon), MAX(lon), MIN(lat), MAX(lat) FROM civic WHERE coord_flag = 1", rs -> {
            System.out.printf("[ANNCSU] bbox coordinate valide: lon %.4f..%.4f lat %.4f..%.4f%n", rs.getDouble(1), rs.getDouble(2), rs.getDouble(3), rs.getDouble(4));
            assertThat(rs.getDouble(1)).isBetween(13.0, 16.5);
            assertThat(rs.getDouble(3)).isBetween(39.5, 41.8);
        });
    }

    @Test
    void indexedSearchesAreFast() {
        String napoli = "063049";
        long streetId = service.searchStreets(napoli, "via toledo", 1).get(0).streetId();
        service.searchMunicipalities("sal", 10); // warm-up (loads the municipality cache)
        report("searchMunicipalities", () -> service.searchMunicipalities("san giorgio", 10), 20);
        report("searchStreets (Napoli, 1st load excluded)", () -> service.searchStreets(napoli, "via mar", 10), 20);
        report("searchCivics", () -> service.searchCivics(napoli, streetId, "1", 10), 20);
        report("resolve (Napoli, Via Toledo, 10)", () -> service.resolve(new AddressQuery("Napoli", "Via Toledo", "10")), 50);
        report("resolve (Salerno, Corso Vittorio Emanuele, 1)", () -> service.resolve(new AddressQuery("Salerno", "C.so Vittorio Emanuele", "1")), 50);
        AnncsuAddressService fresh = new AnncsuAddressService(archive); // empty caches
        long coldMunicipalities = time(() -> fresh.searchMunicipalities("napoli", 3));
        long coldStreets = time(() -> fresh.searchStreets(napoli, "via roma", 5));
        long coldCivics = time(() -> fresh.searchCivics(napoli, streetId, "", 500));
        System.out.printf("[ANNCSU] a freddo: comuni %d ms, strade di Napoli (%d) %d ms, civici di Via Toledo %d ms%n",
                coldMunicipalities / 1_000_000, fresh.searchStreets(napoli, "", 50).size(), coldStreets / 1_000_000, coldCivics / 1_000_000);
    }

    private static void report(String name, Supplier<Object> op, int runs) {
        List<Long> t = new ArrayList<>();
        for (int i = 0; i < runs; i++) t.add(time(op));
        Collections.sort(t);
        long median = t.get(t.size() / 2) / 1000, p95 = t.get((int) (t.size() * 0.95) - 1) / 1000;
        System.out.printf("[ANNCSU] %-48s mediana %6d us   p95 %6d us   (n=%d)%n", name, median, p95, runs);
        assertThat(p95).as(name + " p95 (us)").isLessThan(200_000);
    }

    private static long time(Supplier<Object> op) {
        long t0 = System.nanoTime();
        op.get();
        return System.nanoTime() - t0;
    }
}
