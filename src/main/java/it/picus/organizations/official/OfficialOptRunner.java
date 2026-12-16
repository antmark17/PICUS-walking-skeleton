package it.picus.organizations.official;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.stereotype.Component;

/**
 * Command-line entry point, active only with {@code --picus.official-opt.command=...} (never during a normal start):
 * {@code dry-run} (report only), {@code import}, {@code geolocate}, {@code geolocate-dry-run}, {@code reevaluate},
 * {@code reevaluate-dry-run} (reconsider the negative outcomes only), {@code all}.
 */
@Component
@ConditionalOnProperty(name = "picus.official-opt.command")
class OfficialOptRunner implements ApplicationRunner {

    private final OfficialOptImporter importer;
    private final ApplicationContext context;
    private final String command, source, reportDir;

    OfficialOptRunner(OfficialOptImporter importer, ApplicationContext context,
            @Value("${picus.official-opt.command}") String command,
            @Value("${picus.official-opt.source:classpath:data/official-opt/opt-campania-2026-12-15.json}") String source,
            @Value("${picus.official-opt.report-dir:./.local-data/official-opt/reports}") String reportDir) {
        this.importer = importer; this.context = context; this.command = command; this.source = source; this.reportDir = reportDir;
    }

    @Override
    public void run(ApplicationArguments args) {
        int code = 0;
        try {
            execute();
        } catch (Exception e) {
            System.err.println("Importazione OPT fallita: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            code = 1;
        }
        int exit = SpringApplication.exit(context, () -> 0);
        System.exit(code != 0 ? code : exit);
    }

    private void execute() throws IOException {
        OfficialOptDataset data;
        try (InputStream in = new DefaultResourceLoader().getResource(source.startsWith("classpath:") || source.contains(":") ? source : "file:" + source).getInputStream()) {
            data = OfficialOptDataset.read(in);
        }
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path dir = Path.of(reportDir);
        Files.createDirectories(dir);
        OfficialOptImporter.ImportReport imp = null;
        OfficialOptImporter.GeoReport geo = null;
        switch (command) {
            case "dry-run" -> { imp = importer.importOrganizations(data, true); geo = importer.previewGeolocation(data); }
            case "import" -> imp = importer.importOrganizations(data, false);
            case "geolocate" -> geo = importer.geolocate(false);
            case "geolocate-dry-run" -> geo = importer.geolocate(true);
            case "reevaluate" -> geo = importer.geolocate(false, true);
            case "reevaluate-dry-run" -> geo = importer.geolocate(true, true);
            case "all" -> { imp = importer.importOrganizations(data, false); geo = importer.geolocate(false); }
            default -> throw new IllegalArgumentException("Comando sconosciuto: " + command);
        }
        ObjectMapper json = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
        Path summary = dir.resolve("official-opt-" + command + "-" + stamp + ".json");
        Files.writeString(summary, json.writeValueAsString(java.util.Map.of("comando", command, "import", imp == null ? "" : imp,
                "geolocalizzazione", geo == null ? "" : geo)), StandardCharsets.UTF_8);
        System.out.println("== OPT ufficiali: " + command + " ==");
        if (imp != null) {
            System.out.printf("Fonte: %d righe (dichiarate %d). %s%n", imp.sourceRows(), imp.declaredTotal(), imp.dryRun() ? "[dry-run: nessuna scrittura]" : "");
            System.out.printf("Nuove: %d | gia' importate: %d | esistenti non toccate: %d | duplicate nella fonte: %d | anomalie: %d%n",
                    imp.created(), imp.alreadyImported(), imp.skippedExistingManual(), imp.duplicateKeysInSource(), imp.anomalies().size());
            imp.notes().forEach(n -> System.out.println("  nota: " + n));
        }
        if (geo != null) {
            System.out.printf("Geolocalizzazione%s: organizzazioni %d, elaborate %d, gia' concluse %d%n", geo.dryRun() ? " (anteprima ANNCSU)" : "",
                    geo.organizations(), geo.processed(), geo.alreadyDone());
            System.out.printf("ANNCSU %d | Geoapify %d | precise %d | approssimate %d | da confermare %d | non localizzate %d | da riprovare %d%n",
                    geo.anncsuLocated(), geo.geoapifyLocated(), geo.precise(), geo.approximate(), geo.needsConfirmation(), geo.notLocated(), geo.pendingRetry());
            System.out.printf("Chiamate Geoapify in questa esecuzione: %d (oggi in totale: %d)%n", geo.providerCalls(), geo.budgetUsedToday());
            System.out.println("Per stato: " + geo.byStatus());
            if (geo.stoppedEarly()) System.out.println("INTERROTTA: " + geo.stopReason() + " (rilanciare 'geolocate' per riprendere)");
            Path csv = dir.resolve("opt-non-geolocalizzate-" + stamp + ".csv");
            writeCsv(csv, OfficialOptImporter.notLocated(geo));
            Path all = dir.resolve("opt-geolocalizzazione-" + stamp + ".csv");
            writeCsv(all, geo.rows());
            System.out.println("CSV non geolocalizzate: " + csv.toAbsolutePath());
        }
        System.out.println("Report: " + summary.toAbsolutePath());
    }

    private static void writeCsv(Path file, List<OfficialOptImporter.Row> rows) throws IOException {
        StringBuilder sb = new StringBuilder("\uFEFFid;denominazione;comune;provincia;indirizzo;stato;fonte;livello;affidabilita;esatta;motivo\r\n");
        for (OfficialOptImporter.Row r : rows) {
            sb.append(String.join(";", cell(r.id().toString()), cell(r.name()), cell(r.city()), cell(r.province()), cell(r.address()),
                    cell(r.status()), cell(r.source()), cell(r.level()), cell(r.reliability()), r.exact() ? "si" : "no", cell(r.reason()))).append("\r\n");
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
    }

    /** Quotes the cell and neutralises spreadsheet formulas. */
    private static String cell(String v) {
        String s = v == null ? "" : v;
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
