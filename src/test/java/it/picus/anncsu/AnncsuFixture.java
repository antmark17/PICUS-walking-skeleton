package it.picus.anncsu;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Builds tiny, synthetic ANNCSU source files (zips + xlsx) in the layout of the official open data. */
public final class AnncsuFixture {
    public static final String STRAD_HEADER = "CODICE_COMUNE;CODICE_ISTAT;PROGRESSIVO_NAZIONALE;CODICE_COMUNALE;ODONIMO;LOCALITA';TOTALE_ACCESSI;DIZIONE_LINGUA1;DIZIONE_LINGUA2;";
    public static final String INDIR_HEADER = "CODICE_COMUNE;CODICE_ISTAT;PROGRESSIVO_NAZIONALE;CODICE_COMUNALE;ODONIMO;LOCALITA';DIZIONE_LINGUA1;DIZIONE_LINGUA2;PROGRESSIVO_ACCESSO;CODICE_COMUNALE_ACCESSO;CIVICO;ESPONENTE;SPECIFICITA;METRICO;PROGRESSIVO_SNC;COORD_X_COMUNE;COORD_Y_COMUNE;QUOTA;METODO";

    private final List<String> streets = new ArrayList<>();
    private final List<String> accesses = new ArrayList<>();
    private long nextAccess = 1000;

    public AnncsuFixture street(String istat, long prog, String name, String locality) {
        streets.add("X000;" + istat + ";" + prog + ";;" + name + ";" + (locality == null ? "" : locality) + ";0;;;");
        return this;
    }

    /** @param lon/lat Italian-formatted decimal strings (comma), or empty; @param method ANNCSU METODO or empty. */
    public AnncsuFixture access(String istat, long prog, String name, String civic, String exponent, String lon, String lat, String method) {
        accesses.add("X000;" + istat + ";" + prog + ";;" + name + ";;;;" + (nextAccess++) + ";;" + civic + ";" + exponent
                + ";;;;" + lon + ";" + lat + ";;" + method);
        return this;
    }

    public Path writeInto(Path dir) throws IOException {
        Files.createDirectories(dir);
        zip(dir.resolve("stradarioTest20261201.zip"), "STRAD_TEST.csv", STRAD_HEADER, streets, StandardCharsets.ISO_8859_1);
        zip(dir.resolve("indirizzarioTest20261201.zip"), "INDIR_TEST.csv", INDIR_HEADER, accesses, StandardCharsets.UTF_8);
        xlsx(dir.resolve("Elenco-comuni-test.xlsx"));
        return dir;
    }

    private static void zip(Path file, String entry, String header, List<String> rows, Charset cs) throws IOException {
        try (OutputStream o = Files.newOutputStream(file); ZipOutputStream z = new ZipOutputStream(o)) {
            z.putNextEntry(new ZipEntry(entry));
            z.write((header + "\r\n" + String.join("\r\n", rows) + "\r\n").getBytes(cs));
            z.closeEntry();
        }
    }

    private static void xlsx(Path file) throws IOException {
        String[][] rows = {
            {"Codice Regione", "Codice Comune formato alfanumerico", "Denominazione (Italiana e straniera)", "Denominazione in italiano",
             "Denominazione altra lingua", "Denominazione Regione", "Denominazione dell'Unità territoriale sovracomunale", "Sigla automobilistica", "Codice Catastale del Comune"},
            {"15", "063049", "Napoli", "Napoli", "", "Campania", "Napoli", "NA", "F839"},
            {"15", "063064", "San Giorgio a Cremano", "San Giorgio a Cremano", "", "Campania", "Napoli", "NA", "H892"},
            {"15", "062065", "Sant'Agata de' Goti", "Sant'Agata de' Goti", "", "Campania", "Benevento", "BN", "I233"},
            {"15", "065001", "Acerno", "Acerno", "", "Campania", "Salerno", "SA", "A023"},
            {"15", "064099", "Santa Paolina", "Santa Paolina", "", "Campania", "Avellino", "AV", "I264"},
            {"15", "061099", "Santa Paolina", "Santa Paolina", "", "Campania", "Caserta", "CE", "Z001"},
            {"01", "001001", "Agliè", "Agliè", "", "Piemonte", "Torino", "TO", "A074"},
        };
        StringBuilder strings = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
        StringBuilder sheet = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
        int idx = 0;
        for (int r = 0; r < rows.length; r++) {
            sheet.append("<row r=\"").append(r + 1).append("\">");
            for (int c = 0; c < rows[r].length; c++) {
                strings.append("<si><t>").append(rows[r][c].replace("&", "&amp;").replace("'", "&apos;")).append("</t></si>");
                sheet.append("<c r=\"").append((char) ('A' + c)).append(r + 1).append("\" t=\"s\"><v>").append(idx++).append("</v></c>");
            }
            sheet.append("</row>");
        }
        strings.append("</sst>");
        sheet.append("</sheetData></worksheet>");
        try (OutputStream o = Files.newOutputStream(file); ZipOutputStream z = new ZipOutputStream(o)) {
            put(z, "xl/workbook.xml", "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"S\" sheetId=\"1\" r:id=\"rId7\"/></sheets></workbook>");
            put(z, "xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId7\" Type=\"x\" Target=\"worksheets/sheet1.xml\"/></Relationships>");
            put(z, "xl/sharedStrings.xml", strings.toString());
            put(z, "xl/worksheets/sheet1.xml", sheet.toString());
        }
    }

    private static void put(ZipOutputStream z, String name, String content) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(content.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }

    /** The reference dataset used by the service tests. */
    public static AnncsuFixture standard() {
        AnncsuFixture f = new AnncsuFixture();
        String n = "063049";
        f.street(n, 1, "VIA TOLEDO", null).street(n, 2, "PIAZZA DEL PLEBISCITO", null)
         .street(n, 3, "VIA ROMA", "SCAMPIA").street(n, 4, "VIA ROMA", "POSILLIPO")
         .street(n, 5, "CORSO UMBERTO I", null).street(n, 6, "VIA SANT'ANTONIO ABATE", null)
         .street(n, 7, "VIA DELLA LIBERTÀ", null).street(n, 8, "PIAZZA MICHELE D'ASTE", null)
         .street(n, 9, "VIA SAN GIOVANNI A TEDUCCIO", null).street(n, 10, "VIA MARIO PAGANO", null)
         .street(n, 11, "VIA MARIO PAGANO PRIMO", null);
        // VIA TOLEDO: clustered around (40.8387N, 14.2486E)
        f.access(n, 1, "VIA TOLEDO", "1", "", "14,2486", "40,8387", "1")
         .access(n, 1, "VIA TOLEDO", "2", "", "14,2487", "40,8388", "3")
         .access(n, 1, "VIA TOLEDO", "3", "", "14,2488", "40,8389", "4")
         .access(n, 1, "VIA TOLEDO", "5", "", "14,2490", "40,8390", "4")   // two accesses: lower quality first
         .access(n, 1, "VIA TOLEDO", "5", "", "14,2491", "40,8391", "1")   // ... and a surveyed one
         .access(n, 1, "VIA TOLEDO", "7", "", "", "", "")                  // no coordinates
         .access(n, 1, "VIA TOLEDO", "9", "", "12,4577", "42,1306", "3")   // implausible: 200+ km away
         .access(n, 1, "VIA TOLEDO", "12", "A", "14,2495", "40,8395", "2")
         .access(n, 1, "VIA TOLEDO", "12", "B", "14,2496", "40,8396", "2")
         .access(n, 1, "VIA TOLEDO", "14", "BIS", "14,2497", "40,8397", "5")
         .access(n, 1, "VIA TOLEDO", "0", "SNC", "14,2498", "40,8398", "3")
         .access(n, 2, "PIAZZA DEL PLEBISCITO", "1", "", "14,2490", "40,8358", "1")
         .access(n, 3, "VIA ROMA", "10", "", "14,2300", "40,8700", "3")
         .access(n, 4, "VIA ROMA", "10", "", "14,2000", "40,8300", "3")
         .access(n, 5, "CORSO UMBERTO I", "20", "", "14,2600", "40,8450", "1")
         .access(n, 6, "VIA SANT'ANTONIO ABATE", "4", "", "14,2550", "40,8560", "3")
         .access(n, 7, "VIA DELLA LIBERTÀ", "33", "", "14,2400", "40,8500", "3")
         .access(n, 8, "PIAZZA MICHELE D'ASTE", "2", "", "14,2410", "40,8510", "3")
         .access(n, 9, "VIA SAN GIOVANNI A TEDUCCIO", "8", "", "14,3100", "40,8350", "3")
         .access(n, 10, "VIA MARIO PAGANO", "1", "", "14,2200", "40,8400", "3")
         .access(n, 11, "VIA MARIO PAGANO PRIMO", "1", "", "14,2210", "40,8410", "3");
        String s = "063064";
        f.street(s, 100, "VIA DEL MARE", null).access(s, 100, "VIA DEL MARE", "3", "", "14,3400", "40,8300", "1");
        String a = "062065";
        f.street(a, 200, "VIA D'ASTE", null).access(a, 200, "VIA D'ASTE", "6", "", "14,5000", "41,0900", "3");
        String ac = "065001";   // municipality with no coordinates at all
        f.street(ac, 300, "VIA DUOMO", null).access(ac, 300, "VIA DUOMO", "2", "", "", "", "");
        String sp = "064099";
        f.street(sp, 400, "VIA ROMA", null).access(sp, 400, "VIA ROMA", "1", "", "15,0000", "40,9000", "3");
        String sp2 = "061099";
        f.street(sp2, 500, "VIA ROMA", null).access(sp2, 500, "VIA ROMA", "1", "", "14,0000", "41,1000", "3");
        // an access whose street is not in the stradario
        f.access(n, 9999, "VIA ORFANA", "1", "", "14,2", "40,8", "3");
        return f;
    }
}
