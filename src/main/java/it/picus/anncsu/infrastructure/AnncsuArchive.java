package it.picus.anncsu.infrastructure;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import it.picus.anncsu.api.ArchiveInfo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Read-only handle on the standalone ANNCSU H2 file. Deliberately NOT a {@code DataSource} bean: the operational
 * PICUS datasource and its JPA auto-configuration stay untouched. Opened lazily, so a missing archive never
 * prevents the application from starting.
 */
@Component
public class AnncsuArchive implements DisposableBean {

    private final Path file;
    private final boolean enabled;
    private volatile HikariDataSource pool;
    private volatile JdbcTemplate jdbc;

    public AnncsuArchive(@Value("${picus.anncsu.enabled:true}") boolean enabled,
                         @Value("${picus.anncsu.archive-file:./.local-data/anncsu/anncsu.mv.db}") String archiveFile) {
        this.enabled = enabled;
        this.file = Path.of(archiveFile).toAbsolutePath();
    }

    public Path file() { return file; }

    public boolean isAvailable() { return template() != null; }

    /** @return the template, or {@code null} when disabled / not imported / unreadable */
    public JdbcTemplate template() {
        JdbcTemplate t = jdbc;
        if (t != null) return t;
        if (!enabled || !Files.isRegularFile(file)) return null;
        synchronized (this) {
            if (jdbc != null) return jdbc;
            try {
                HikariConfig cfg = new HikariConfig();
                cfg.setJdbcUrl("jdbc:h2:file:" + AnncsuImporter.stripSuffix(file) + ";ACCESS_MODE_DATA=r;IFEXISTS=TRUE");
                cfg.setUsername("sa");
                cfg.setPassword("");
                cfg.setMaximumPoolSize(4);
                cfg.setReadOnly(true);
                cfg.setPoolName("anncsu-archive");
                cfg.setInitializationFailTimeout(-1);
                HikariDataSource ds = new HikariDataSource(cfg);
                JdbcTemplate candidate = new JdbcTemplate((DataSource) ds);
                candidate.queryForObject("SELECT COUNT(*) FROM meta", Long.class); // fails fast on a foreign/corrupt file
                pool = ds;
                jdbc = candidate;
            } catch (RuntimeException e) {
                close();
                return null;
            }
            return jdbc;
        }
    }

    public ArchiveInfo info() {
        JdbcTemplate t = template();
        if (t == null) return ArchiveInfo.unavailable();
        Map<String, String> m = new java.util.HashMap<>();
        t.query("SELECT k, v FROM meta", rs -> { m.put(rs.getString(1), rs.getString(2)); });
        return new ArchiveInfo(true, m.get("dataset_date"),
                m.get("imported_at") == null ? null : Instant.parse(m.get("imported_at")),
                num(m, "count_comuni"), num(m, "count_streets"), num(m, "count_accesses"),
                num(m, "count_accesses_with_coordinates"), m.get("license"), m.get("attribution"));
    }

    private static long num(Map<String, String> m, String k) {
        try { return Long.parseLong(m.get(k)); } catch (RuntimeException e) { return 0; }
    }

    /** Releases the file so it can be replaced by a new import; the next call reopens it. */
    public synchronized void close() {
        if (pool != null) pool.close();
        pool = null;
        jdbc = null;
    }

    @Override public void destroy() { close(); }
}
