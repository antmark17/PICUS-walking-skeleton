package it.picus.reporting.domain;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import org.apache.pdfbox.Loader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipInputStream;

/** Structural checks only. No field validation, signature verification or malware scanning. */
public final class QuarterlyDocumentPolicy {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final long MAX_EXPANDED = 40L * 1024 * 1024;
    private QuarterlyDocumentPolicy() {}

    public static void validate(String filename, byte[] bytes) {
        if (filename == null || filename.length() > 150 || filename.contains("..")
                || !filename.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} ._-]*")) {
            throw new IllegalArgumentException("Nome documento non valido");
        }
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("Dimensione documento non valida");
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            if (bytes.length < 10 || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
                throw new IllegalArgumentException("Documento PDF non valido");
            }
            String end = new String(bytes, Math.max(0, bytes.length - 1024), Math.min(1024, bytes.length), StandardCharsets.ISO_8859_1);
            if (!end.stripTrailing().endsWith("%%EOF")) throw new IllegalArgumentException("PDF incompleto");
            try (var document = Loader.loadPDF(bytes)) {
                if (document.isEncrypted() || document.getNumberOfPages() < 1) {
                    throw new IllegalArgumentException("PDF cifrato o senza pagine");
                }
            } catch (IOException ex) {
                throw new IllegalArgumentException("Struttura PDF non valida", ex);
            }
        } else if (lower.endsWith(".xlsx")) {
            validateWorkbook(bytes);
        } else {
            throw new IllegalArgumentException("Sono ammessi PDF e XLSX");
        }
    }

    private static void validateWorkbook(byte[] bytes) {
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K' || bytes[2] != 3 || bytes[3] != 4) {
            throw new IllegalArgumentException("Documento XLSX non valido");
        }
        Set<String> entries = new HashSet<>();
        long expanded = 0;
        boolean hasSheet = false;
        byte[] buffer = new byte[8192];
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                String lower = name.toLowerCase(Locale.ROOT);
                if (name.length() > 250 || name.startsWith("/") || name.contains("\\") || name.contains("..")
                        || !entries.add(name) || entries.size() > 1000
                        || lower.contains("vbaproject") || lower.startsWith("xl/externallinks/")
                        || lower.startsWith("xl/embeddings/") || lower.startsWith("xl/activex/")) {
                    throw new IllegalArgumentException("Struttura XLSX non ammessa");
                }
                String expectedRoot = switch (name) {
                    case "[Content_Types].xml" -> "Types";
                    case "_rels/.rels", "xl/_rels/workbook.xml.rels" -> "Relationships";
                    case "xl/workbook.xml" -> "workbook";
                    default -> name.matches("xl/worksheets/[^/]+[.]xml") ? "worksheet" : null;
                };
                var xml = expectedRoot == null ? null : new ByteArrayOutputStream();
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    expanded += read;
                    if (expanded > MAX_EXPANDED) throw new IllegalArgumentException("XLSX troppo grande dopo decompressione");
                    if (xml != null) xml.write(buffer, 0, read);
                }
                if (xml != null) {
                    validateXml(xml.toByteArray(), expectedRoot);
                    if (expectedRoot.equals("worksheet")) hasSheet = true;
                }
                zip.closeEntry();
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Archivio XLSX non valido", ex);
        }
        if (!entries.containsAll(Set.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels"))
                || !hasSheet) {
            throw new IllegalArgumentException("Componenti XLSX mancanti");
        }
    }

    private static void validateXml(byte[] bytes, String root) {
        var factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setXMLResolver((a, b, c, d) -> { throw new XMLStreamException("External XML resource forbidden"); });
        boolean seen = false;
        boolean workbookType = false;
        try {
            var reader = factory.createXMLStreamReader(new ByteArrayInputStream(bytes));
            try {
                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.DTD || event == XMLStreamConstants.ENTITY_REFERENCE) {
                        throw new IllegalArgumentException("DTD o entita XML non ammesse");
                    }
                    if (event != XMLStreamConstants.START_ELEMENT) continue;
                    if (!seen) {
                        if (!root.equals(reader.getLocalName())) throw new IllegalArgumentException("Radice XML non valida");
                        seen = true;
                    }
                    if (root.equals("Types") && reader.getLocalName().equals("Override")) {
                        String part = reader.getAttributeValue(null, "PartName");
                        String type = reader.getAttributeValue(null, "ContentType");
                        if ("/xl/workbook.xml".equals(part) && "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml".equals(type)) workbookType = true;
                    }
                    if (root.equals("Relationships") && "External".equalsIgnoreCase(reader.getAttributeValue(null, "TargetMode"))) {
                        throw new IllegalArgumentException("Relazione esterna non ammessa");
                    }
                }
            } finally { reader.close(); }
        } catch (XMLStreamException ex) { throw new IllegalArgumentException("XML non valido", ex); }
        if (!seen || (root.equals("Types") && !workbookType)) throw new IllegalArgumentException("Tipo workbook non valido");
    }
}
