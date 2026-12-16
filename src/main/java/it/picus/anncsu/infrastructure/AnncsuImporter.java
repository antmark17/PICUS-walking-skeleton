package it.picus.anncsu.infrastructure;

import it.picus.anncsu.application.AddressNormalizer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Rebuilds the local ANNCSU archive from the three official files. The archive is built from scratch in a
 * sibling file and swapped in at the end, so a repeated import is idempotent (no duplicates by construction)
 * and a failed import never damages the archive in use.
 */
public final class AnncsuImporter {

    public static final String LICENSE = "Creative Commons BY 4.0";
    public static final String ATTRIBUTION =
            "Fonte: ANNCSU - Archivio Nazionale dei Numeri Civici delle Strade Urbane (ISTAT / Agenzia delle Entrate), "
            + "licenza CC BY 4.0; elenco comuni: ISTAT.";

    private static final int BATCH = 5000;
    /** Continental Italy plus islands, a gross sanity box. */
    private static final double MIN_LON = 6.0, MAX_LON = 19.0, MIN_LAT = 35.5, MAX_LAT = 47.5;
    /** A position farther than this from the median position of its own Comune is considered an anomaly. */
    static final double MAX_DISTANCE_FROM_MEDIAN_KM = 30.0;
    private static final Pattern DATE_IN_NAME = Pattern.compile("(20\\d{6})");

    public record Report(Path archive, long municipalities, long streets, long accesses, long withCoordinates,
                         long rejectedOutliers, long rejectedNoMethod, long orphanAccesses,
                         long municipalitiesMissingFromList, Map<Integer, Long> accessesByMethod, long millis) {}

    private final Consumer<String> log;

    public AnncsuImporter(Consumer<String> log) { this.log = log; }

    public Report importAll(Path indirizzarioZip, Path stradarioZip, Path comuniXlsx, Path archiveFile) throws Exception {
        long t0 = System.currentTimeMillis();
        String base = stripSuffix(archiveFile);
        Path buildFile = archiveFile.resolveSibling(Path.of(base).getFileName() + "-build.mv.db");
        Path parent = archiveFile.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Files.deleteIfExists(buildFile);
        String buildUrl = "jdbc:h2:file:" + parent.resolve(Path.of(base).getFileName() + "-build").toString().replace('\\', '/');
        Report report;
        try (Connection c = DriverManager.getConnection(buildUrl, "sa", "")) {
            c.setAutoCommit(false);
            try (Statement s = c.createStatement()) {
                for (String ddl : AnncsuSchema.TABLES) s.execute(ddl);
            }
            Set<String> streetKeys = new HashSet<>();
            Set<String> streetIstats = new HashSet<>();
            long streets = loadStreets(c, stradarioZip, streetIstats, streetKeys);
            loadMunicipalities(c, comuniXlsx, streetIstats);
            long[] counters = loadAccesses(c, indirizzarioZip, streetKeys);
            try (Statement s = c.createStatement()) {
                for (String ddl : AnncsuSchema.INDEXES) s.execute(ddl);
                s.execute("UPDATE street s SET civic_count = (SELECT COUNT(*) FROM (SELECT DISTINCT istat, street_prog, civ_num, esp FROM civic) x"
                        + " WHERE x.istat = s.istat AND x.street_prog = s.prog)");
            }
            c.commit();
            long outliers = rejectOutliers(c);
            Map<Integer, Long> byMethod = new LinkedHashMap<>();
            long withCoords;
            try (Statement s = c.createStatement()) {
                try (ResultSet rs = s.executeQuery("SELECT metodo, COUNT(*) FROM civic WHERE coord_flag = 1 GROUP BY metodo ORDER BY metodo")) {
                    while (rs.next()) byMethod.put(rs.getInt(1), rs.getLong(2));
                }
                withCoords = byMethod.values().stream().mapToLong(Long::longValue).sum();
            }
            long municipalities = count(c, "comune");
            Instant now = Instant.now();
            writeMeta(c, "dataset_date", datasetDate(indirizzarioZip));
            writeMeta(c, "imported_at", now.toString());
            writeMeta(c, "license", LICENSE);
            writeMeta(c, "attribution", ATTRIBUTION);
            writeMeta(c, "source_indirizzario", indirizzarioZip.getFileName() + " sha256=" + sha256(indirizzarioZip));
            writeMeta(c, "source_stradario", stradarioZip.getFileName() + " sha256=" + sha256(stradarioZip));
            writeMeta(c, "source_comuni", comuniXlsx.getFileName() + " sha256=" + sha256(comuniXlsx));
            writeMeta(c, "count_comuni", Long.toString(municipalities));
            writeMeta(c, "count_streets", Long.toString(streets));
            writeMeta(c, "count_accesses", Long.toString(counters[0]));
            writeMeta(c, "count_accesses_with_coordinates", Long.toString(withCoords));
            writeMeta(c, "count_rejected_outliers", Long.toString(outliers));
            writeMeta(c, "count_rejected_no_method", Long.toString(counters[2]));
            writeMeta(c, "count_orphan_accesses", Long.toString(counters[1]));
            c.commit();
            try (Statement s = c.createStatement()) { s.execute("SHUTDOWN COMPACT"); }
            report = new Report(archiveFile, municipalities, streets, counters[0], withCoords, outliers, counters[2],
                    counters[1], municipalitiesMissingFromList, byMethod, 0);
        }
        Files.move(buildFile, archiveFile, StandardCopyOption.REPLACE_EXISTING);
        Report done = new Report(report.archive(), report.municipalities(), report.streets(), report.accesses(),
                report.withCoordinates(), report.rejectedOutliers(), report.rejectedNoMethod(), report.orphanAccesses(),
                report.municipalitiesMissingFromList(), report.accessesByMethod(), System.currentTimeMillis() - t0);
        log.accept("Archivio ANNCSU pronto: " + archiveFile + " (" + Files.size(archiveFile) / (1024 * 1024) + " MB)");
        return done;
    }

    private long municipalitiesMissingFromList;

    // ---- comuni ---------------------------------------------------------------------------------------------

    /** Only municipalities that have streets in the imported dataset are kept (the workbook lists all of Italy). */
    private void loadMunicipalities(Connection c, Path xlsx, Set<String> withStreets) throws Exception {
        Set<String> seen = new HashSet<>();
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO comune VALUES (?,?,?,?,?,?,?)");
             PreparedStatement pa = c.prepareStatement("INSERT INTO comune_alias VALUES (?,?)")) {
            new XlsxMunicipalityReader().read(xlsx, r -> {
                try {
                    if (!withStreets.contains(r.istat()) || !seen.add(r.istat())) return;
                    String name = r.name().isEmpty() ? r.combinedName() : r.name();
                    String norm = AddressNormalizer.normalize(name);
                    ps.setString(1, r.istat()); ps.setString(2, r.cadastral()); ps.setString(3, name);
                    ps.setString(4, norm); ps.setString(5, r.provinceSigla()); ps.setString(6, r.province());
                    ps.setString(7, r.region());
                    ps.addBatch();
                    Set<String> aliases = new HashSet<>();
                    for (String alt : List.of(r.alternateName(), r.combinedName())) {
                        for (String part : alt.split("/")) {
                            String a = AddressNormalizer.normalize(part);
                            if (!a.isEmpty() && !a.equals(norm)) aliases.add(a);
                        }
                    }
                    for (String a : aliases) { pa.setString(1, r.istat()); pa.setString(2, a); pa.addBatch(); }
                } catch (SQLException e) { throw new IllegalStateException(e); }
            });
            ps.executeBatch();
            pa.executeBatch();
        }
        c.commit();
        Set<String> missing = new HashSet<>(withStreets);
        missing.removeAll(seen);
        municipalitiesMissingFromList = missing.size();
        log.accept("Comuni caricati: " + seen.size() + " (codici ISTAT con strade ma assenti dall'elenco comuni: " + missing.size() + ")");
    }

    // ---- strade ---------------------------------------------------------------------------------------------

    private long loadStreets(Connection c, Path zip, Set<String> istats, Set<String> keys) throws Exception {
        long n = 0;
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO street(istat, prog, odonimo, norm, localita) VALUES (?,?,?,?,?)")) {
            try (CsvSource src = CsvSource.open(zip)) {
                int istat = src.col("CODICE_ISTAT"), prog = src.col("PROGRESSIVO_NAZIONALE"),
                    odo = src.col("ODONIMO"), loc = src.col("LOCALITA'");
                String[] f;
                while ((f = src.next()) != null) {
                    String key = f[istat] + "/" + f[prog];
                    if (!keys.add(key)) continue;
                    istats.add(f[istat]);
                    ps.setString(1, f[istat]); ps.setLong(2, Long.parseLong(f[prog]));
                    ps.setString(3, f[odo]); ps.setString(4, AddressNormalizer.normalize(f[odo]));
                    ps.setString(5, f[loc].isEmpty() ? null : f[loc]);
                    ps.addBatch();
                    if (++n % BATCH == 0) ps.executeBatch();
                }
            }
            ps.executeBatch();
        }
        c.commit();
        log.accept("Strade caricate: " + n);
        return n;
    }

    // ---- accessi --------------------------------------------------------------------------------------------

    /** @return {accesses, orphans, rejectedNoMethod} */
    private long[] loadAccesses(Connection c, Path zip, Set<String> streetKeys) throws Exception {
        long n = 0, orphans = 0, noMethod = 0;
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO civic VALUES (?,?,?,?,?,?,?,?,?,?,?,?)");
             CsvSource src = CsvSource.open(zip)) {
            int istat = src.col("CODICE_ISTAT"), prog = src.col("PROGRESSIVO_NAZIONALE"), acc = src.col("PROGRESSIVO_ACCESSO"),
                civ = src.col("CIVICO"), esp = src.col("ESPONENTE"), spec = src.col("SPECIFICITA"), met = src.col("METRICO"),
                x = src.col("COORD_X_COMUNE"), y = src.col("COORD_Y_COMUNE"), metodo = src.col("METODO");
            String[] f;
            while ((f = src.next()) != null) {
                if (!streetKeys.contains(f[istat] + "/" + f[prog])) { orphans++; continue; }
                int num = f[civ].matches("\\d{1,6}") ? Integer.parseInt(f[civ]) : 0;
                String exp = AddressNormalizer.normalizeExponent(f[esp]);
                int method = f[metodo].matches("[1-5]") ? Integer.parseInt(f[metodo]) : 0;
                Double lon = parseCoord(f[x]), lat = parseCoord(f[y]);
                int flag = 0;
                if (lon != null && lat != null) {
                    if (lon < MIN_LON || lon > MAX_LON || lat < MIN_LAT || lat > MAX_LAT) flag = 2;
                    else if (method == 0) { flag = 3; noMethod++; }
                    else flag = 1;
                }
                if (flag != 1) { lon = null; lat = null; }
                ps.setLong(1, Long.parseLong(f[acc])); ps.setString(2, f[istat]); ps.setLong(3, Long.parseLong(f[prog]));
                ps.setInt(4, num); ps.setString(5, f[civ].isEmpty() ? null : f[civ]); ps.setString(6, exp);
                ps.setString(7, f[spec].isEmpty() ? null : f[spec]); ps.setString(8, f[met].isEmpty() ? null : f[met]);
                ps.setObject(9, lon); ps.setObject(10, lat); ps.setInt(11, method); ps.setInt(12, flag);
                ps.addBatch();
                if (++n % BATCH == 0) { ps.executeBatch(); if (n % 500_000 == 0) { c.commit(); log.accept("  accessi: " + n); } }
            }
            ps.executeBatch();
        }
        c.commit();
        log.accept("Accessi caricati: " + n + " (orfani scartati: " + orphans + ")");
        return new long[] {n, orphans, noMethod};
    }

    private static Double parseCoord(String s) {
        if (s.isEmpty()) return null;
        try {
            double d = Double.parseDouble(s.replace(',', '.'));
            return Double.isFinite(d) && d != 0.0 ? d : null;
        } catch (NumberFormatException e) { return null; }
    }

    /** Flags (and nulls) positions farther than {@value #MAX_DISTANCE_FROM_MEDIAN_KM} km from their Comune's median. */
    private long rejectOutliers(Connection c) throws SQLException {
        long total = 0;
        List<double[]> centers = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        try (Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT istat, MEDIAN(lon), MEDIAN(lat) FROM civic WHERE coord_flag = 1 GROUP BY istat")) {
            while (rs.next()) { codes.add(rs.getString(1)); centers.add(new double[] {rs.getDouble(2), rs.getDouble(3)}); }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE civic SET lon = NULL, lat = NULL, coord_flag = 2 WHERE istat = ? AND coord_flag = 1 AND "
                + "SQRT(POWER((lon - ?) * ?, 2) + POWER((lat - ?) * 111.2, 2)) > ?")) {
            for (int i = 0; i < codes.size(); i++) {
                double[] m = centers.get(i);
                ps.setString(1, codes.get(i)); ps.setDouble(2, m[0]);
                ps.setDouble(3, 111.32 * Math.cos(Math.toRadians(m[1])));
                ps.setDouble(4, m[1]); ps.setDouble(5, MAX_DISTANCE_FROM_MEDIAN_KM);
                total += ps.executeUpdate();
            }
        }
        total = countFlag(c, 2); // includes the sanity-box rejections done while loading
        c.commit();
        log.accept("Coordinate scartate perche' anomale: " + total);
        return total;
    }

    private static long countFlag(Connection c, int flag) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM civic WHERE coord_flag = " + flag)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static long count(Connection c, String table) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private static void writeMeta(Connection c, String k, String v) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("MERGE INTO meta(k, v) KEY(k) VALUES (?, ?)")) {
            ps.setString(1, k); ps.setString(2, v); ps.executeUpdate();
        }
    }

    private static String datasetDate(Path zip) {
        Matcher m = DATE_IN_NAME.matcher(zip.getFileName().toString());
        if (!m.find()) return "unknown";
        String d = m.group(1);
        return d.substring(0, 4) + "-" + d.substring(4, 6) + "-" + d.substring(6);
    }

    private static String sha256(Path p) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(p)) {
            byte[] buf = new byte[1 << 16];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /** "x/anncsu.mv.db" or "x/anncsu" -> "x/anncsu". */
    static String stripSuffix(Path archive) {
        String s = archive.toAbsolutePath().toString().replace('\\', '/');
        return s.endsWith(".mv.db") ? s.substring(0, s.length() - 6) : s;
    }

    // ---- CSV (semicolon separated, header row, no quoting in the official files) -----------------------------

    private static final class CsvSource implements AutoCloseable {
        private final ZipFile zip;
        private final BufferedReader reader;
        private final Map<String, Integer> header = new LinkedHashMap<>();

        private CsvSource(ZipFile zip, BufferedReader reader) { this.zip = zip; this.reader = reader; }

        static CsvSource open(Path zipPath) throws IOException {
            ZipFile zf = new ZipFile(zipPath.toFile());
            ZipEntry entry = zf.stream().filter(e -> e.getName().toLowerCase().endsWith(".csv")).findFirst()
                    .orElseThrow(() -> new IOException("Nessun CSV in " + zipPath));
            // ISO-8859-1 maps bytes 1:1, so each line can be re-decoded as UTF-8 when it is valid UTF-8.
            BufferedReader r = new BufferedReader(new InputStreamReader(zf.getInputStream(entry), StandardCharsets.ISO_8859_1), 1 << 16);
            CsvSource s = new CsvSource(zf, r);
            String h = r.readLine();
            if (h == null) throw new IOException("CSV vuoto in " + zipPath);
            String[] cols = split(h.startsWith("\uFEFF") ? h.substring(1) : h);
            for (int i = 0; i < cols.length; i++) s.header.put(cols[i].trim(), i);
            return s;
        }

        int col(String name) {
            Integer i = header.get(name);
            if (i == null) throw new IllegalStateException("Colonna mancante '" + name + "'; presenti: " + header.keySet());
            return i;
        }

        String[] next() throws IOException {
            String line;
            do { line = reader.readLine(); } while (line != null && line.isBlank());
            if (line == null) return null;
            String[] f = split(redecode(line));
            if (f.length >= header.size()) return f;
            String[] padded = new String[header.size()];
            for (int i = 0; i < padded.length; i++) padded[i] = i < f.length ? f[i] : "";
            return padded;
        }

        private static String[] split(String line) {
            String[] f = line.split(";", -1);
            for (int i = 0; i < f.length; i++) f[i] = f[i].trim();
            return f;
        }

        private static String redecode(String latin1) {
            boolean ascii = true;
            for (int i = 0; i < latin1.length(); i++) if (latin1.charAt(i) > 127) { ascii = false; break; }
            if (ascii) return latin1;
            try {
                return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(latin1.getBytes(StandardCharsets.ISO_8859_1))).toString();
            } catch (CharacterCodingException e) {
                return latin1; // genuine Latin-1 / Windows-1252
            }
        }

        @Override public void close() throws IOException { reader.close(); zip.close(); }
    }
}
