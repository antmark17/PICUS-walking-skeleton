package it.picus.anncsu.tool;

import it.picus.anncsu.infrastructure.AnncsuImporter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Standalone command line importer (no Spring context, so the operational database is never opened).
 *
 * <pre>
 * java -Dloader.main=it.picus.anncsu.tool.AnncsuImportCli -cp target/picus-walking-skeleton-0.0.1-SNAPSHOT.jar \
 *      org.springframework.boot.loader.launch.PropertiesLauncher &lt;sourceDir&gt; [archiveFile]
 * </pre>
 * {@code sourceDir} holds {@code indirizzario*.zip}, {@code stradario*.zip} and {@code Elenco-comuni*.xlsx}.
 * The default archive is {@code ./.local-data/anncsu/anncsu.mv.db}. Stop the application before importing.
 */
public final class AnncsuImportCli {
    private AnncsuImportCli() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Uso: AnncsuImportCli <cartella-sorgenti> [file-archivio]");
            System.exit(2);
        }
        Path dir = Path.of(args[0]);
        Path archive = Path.of(args.length > 1 ? args[1] : "./.local-data/anncsu/anncsu.mv.db");
        Path indir = find(dir, "indirizzario", ".zip"), strad = find(dir, "stradario", ".zip"), comuni = find(dir, "elenco-comuni", ".xlsx");
        var report = new AnncsuImporter(System.out::println).importAll(indir, strad, comuni, archive);
        System.out.println(report);
    }

    private static Path find(Path dir, String prefix, String suffix) throws Exception {
        try (var s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).startsWith(prefix)
                            && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(suffix))
                    .sorted().reduce((a, b) -> b)
                    .orElseThrow(() -> new IllegalArgumentException("File '" + prefix + "*" + suffix + "' non trovato in " + dir));
        }
    }
}
