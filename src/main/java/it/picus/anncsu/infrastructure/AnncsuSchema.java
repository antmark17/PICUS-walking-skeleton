package it.picus.anncsu.infrastructure;

/** DDL of the standalone ANNCSU archive (a separate H2 file, never the operational PICUS database). */
final class AnncsuSchema {
    static final String[] TABLES = {
        "CREATE TABLE meta(k VARCHAR(64) PRIMARY KEY, v VARCHAR(2000))",
        "CREATE TABLE comune(istat VARCHAR(6) PRIMARY KEY, cadastral VARCHAR(4), name VARCHAR(160) NOT NULL,"
            + " name_norm VARCHAR(160) NOT NULL, province_sigla VARCHAR(4), province_name VARCHAR(100), region VARCHAR(60))",
        "CREATE TABLE comune_alias(istat VARCHAR(6) NOT NULL, name_norm VARCHAR(160) NOT NULL, PRIMARY KEY(istat, name_norm))",
        "CREATE TABLE street(istat VARCHAR(6) NOT NULL, prog BIGINT NOT NULL, odonimo VARCHAR(400) NOT NULL,"
            + " norm VARCHAR(400) NOT NULL, localita VARCHAR(200), civic_count INT DEFAULT 0 NOT NULL, PRIMARY KEY(istat, prog))",
        // coord_flag: 0 none, 1 usable, 2 rejected (implausible position), 3 rejected (coordinates without METODO)
        "CREATE TABLE civic(access_id BIGINT PRIMARY KEY, istat VARCHAR(6) NOT NULL, street_prog BIGINT NOT NULL,"
            + " civ_num INT NOT NULL, civ_text VARCHAR(16), esp VARCHAR(24) NOT NULL, spec VARCHAR(40), metrico VARCHAR(24),"
            + " lon DOUBLE, lat DOUBLE, metodo TINYINT NOT NULL, coord_flag TINYINT NOT NULL)"
    };
    static final String[] INDEXES = {
        "CREATE INDEX ix_civic_street ON civic(istat, street_prog, civ_num, esp)",
        "CREATE INDEX ix_comune_name ON comune(name_norm)",
        "CREATE INDEX ix_alias_name ON comune_alias(name_norm)"
    };
    private AnncsuSchema() {}
}
