package it.picus.anncsu.infrastructure;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Minimal, dependency-free reader of the ISTAT "Elenco comuni italiani" workbook (first sheet only).
 * Columns are located by header text, not by position, so ISTAT can reorder them.
 */
final class XlsxMunicipalityReader {

    record Row(String istat, String name, String alternateName, String combinedName, String region,
               String province, String provinceSigla, String cadastral) {}

    private final XMLInputFactory xml = hardenedFactory();

    private static XMLInputFactory hardenedFactory() {
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return f;
    }

    void read(Path xlsx, Consumer<Row> sink) throws IOException, XMLStreamException {
        try (ZipFile zip = new ZipFile(xlsx.toFile())) {
            List<String> shared = sharedStrings(zip);
            String sheetPath = firstSheetPath(zip);
            try (InputStream in = zip.getInputStream(zip.getEntry(sheetPath))) {
                readSheet(in, shared, sink);
            }
        }
    }

    private List<String> sharedStrings(ZipFile zip) throws IOException, XMLStreamException {
        List<String> out = new ArrayList<>();
        ZipEntry e = zip.getEntry("xl/sharedStrings.xml");
        if (e == null) return out;
        try (InputStream in = zip.getInputStream(e)) {
            XMLStreamReader r = xml.createXMLStreamReader(in);
            StringBuilder cur = null;
            boolean inT = false;
            while (r.hasNext()) {
                int ev = r.next();
                if (ev == XMLStreamConstants.START_ELEMENT) {
                    String n = r.getLocalName();
                    if (n.equals("si")) cur = new StringBuilder();
                    else if (n.equals("t")) inT = true;
                } else if (ev == XMLStreamConstants.CHARACTERS && inT && cur != null) {
                    cur.append(r.getText());
                } else if (ev == XMLStreamConstants.END_ELEMENT) {
                    String n = r.getLocalName();
                    if (n.equals("t")) inT = false;
                    else if (n.equals("si")) { out.add(cur.toString()); cur = null; }
                }
            }
        }
        return out;
    }

    private String firstSheetPath(ZipFile zip) throws IOException, XMLStreamException {
        String rid = null;
        try (InputStream in = zip.getInputStream(zip.getEntry("xl/workbook.xml"))) {
            XMLStreamReader r = xml.createXMLStreamReader(in);
            while (r.hasNext() && rid == null) {
                if (r.next() == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("sheet")) {
                    for (int i = 0; i < r.getAttributeCount(); i++) {
                        if (r.getAttributeLocalName(i).equals("id")) rid = r.getAttributeValue(i);
                    }
                }
            }
        }
        if (rid == null) throw new IOException("Workbook senza fogli: " + zip.getName());
        try (InputStream in = zip.getInputStream(zip.getEntry("xl/_rels/workbook.xml.rels"))) {
            XMLStreamReader r = xml.createXMLStreamReader(in);
            while (r.hasNext()) {
                if (r.next() == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("Relationship")
                        && rid.equals(r.getAttributeValue(null, "Id"))) {
                    String t = r.getAttributeValue(null, "Target");
                    return t.startsWith("/") ? t.substring(1) : "xl/" + t;
                }
            }
        }
        throw new IOException("Relazione del foglio non trovata: " + rid);
    }

    private void readSheet(InputStream in, List<String> shared, Consumer<Row> sink) throws XMLStreamException {
        XMLStreamReader r = xml.createXMLStreamReader(in);
        Map<String, String> row = new HashMap<>();
        Map<String, String> header = null; // header text -> column letters
        String col = null, type = null;
        StringBuilder val = null;
        while (r.hasNext()) {
            int ev = r.next();
            if (ev == XMLStreamConstants.START_ELEMENT) {
                switch (r.getLocalName()) {
                    case "row" -> row = new HashMap<>();
                    case "c" -> {
                        String ref = r.getAttributeValue(null, "r");
                        int i = 0;
                        while (i < ref.length() && Character.isLetter(ref.charAt(i))) i++;
                        col = ref.substring(0, i);
                        type = r.getAttributeValue(null, "t");
                        val = null;
                    }
                    case "v", "t" -> { if (col != null) val = new StringBuilder(); }
                    default -> { }
                }
            } else if (ev == XMLStreamConstants.CHARACTERS && val != null) {
                val.append(r.getText());
            } else if (ev == XMLStreamConstants.END_ELEMENT) {
                switch (r.getLocalName()) {
                    case "v", "t" -> {
                        if (val != null && col != null) {
                            String text = val.toString();
                            row.put(col, "s".equals(type) ? shared.get(Integer.parseInt(text.trim())) : text);
                            val = null;
                        }
                    }
                    case "row" -> {
                        if (header == null) {
                            if (row.values().stream().anyMatch(v -> v.toLowerCase().contains("codice comune formato alfanumerico"))) {
                                header = new HashMap<>();
                                for (var e : row.entrySet()) header.put(e.getValue().toLowerCase().replaceAll("\\s+", " ").trim(), e.getKey());
                            }
                        } else {
                            Row parsed = toRow(row, header);
                            if (parsed != null) sink.accept(parsed);
                        }
                    }
                    default -> { }
                }
            }
        }
        if (header == null) throw new XMLStreamException("Intestazione 'Codice Comune formato alfanumerico' non trovata");
    }

    private static String cell(Map<String, String> row, Map<String, String> header, String... startsWith) {
        for (var h : header.entrySet()) {
            for (String s : startsWith) {
                if (h.getKey().startsWith(s)) {
                    String v = row.get(h.getValue());
                    return v == null ? "" : v.trim();
                }
            }
        }
        return "";
    }

    private static Row toRow(Map<String, String> row, Map<String, String> header) {
        String istat = cell(row, header, "codice comune formato alfanumerico");
        if (!istat.matches("\\d{6}")) return null;
        return new Row(istat,
                cell(row, header, "denominazione in italiano"),
                cell(row, header, "denominazione altra lingua"),
                cell(row, header, "denominazione (italiana e straniera)"),
                cell(row, header, "denominazione regione"),
                cell(row, header, "denominazione dell"),
                cell(row, header, "sigla automobilistica"),
                cell(row, header, "codice catastale"));
    }
}
