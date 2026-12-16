package it.picus.reporting.domain;

import org.junit.jupiter.api.Test;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.jupiter.api.Assertions.*;

class QuarterlyDocumentPolicyTest {
    private static byte[] pdf() {
        try (var document = new org.apache.pdfbox.pdmodel.PDDocument(); var out = new ByteArrayOutputStream()) {
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage()); document.save(out); return out.toByteArray();
        } catch (java.io.IOException ex) { throw new AssertionError(ex); }
    }
    @Test void acceptsRealPdf() { assertDoesNotThrow(() -> QuarterlyDocumentPolicy.validate("scheda.pdf", pdf())); }
    @Test void rejectsHeaderAndTrailerWithoutPdfStructure() {
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.pdf", "%PDF-1.7\n%%EOF\n".getBytes(StandardCharsets.US_ASCII)));
    }
    @Test void rejectsFakePdf() { assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.pdf", "not pdf".getBytes())); }
    @Test void rejectsTruncatedPdf() { assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.pdf", "%PDF-1.7 incomplete".getBytes())); }
    @Test void rejectsUnsupportedFormatAndUnsafeFilename() {
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.exe", pdf()));
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("../scheda.pdf", pdf()));
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("x\\scheda.pdf", pdf()));
    }
    @Test void rejectsEmptyAndOversizedFile() {
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.pdf", new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.pdf", new byte[QuarterlyDocumentPolicy.MAX_BYTES + 1]));
    }
    @Test void acceptsBasicWorkbookContainer() throws Exception { assertDoesNotThrow(() -> QuarterlyDocumentPolicy.validate("scheda.xlsx", workbook(null))); }
    @Test void rejectsZipWithoutWorkbookParts() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.xlsx", zip("other.txt")));
    }
    @Test void rejectsWorkbookWithMacrosOrExternalLinks() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.xlsx", workbook("xl/vbaProject.bin")));
        assertThrows(IllegalArgumentException.class, () -> QuarterlyDocumentPolicy.validate("scheda.xlsx", workbook("xl/externalLinks/externalLink1.xml")));
    }
    private static byte[] workbook(String extra) throws Exception {
        var names = new java.util.ArrayList<>(java.util.List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml"));
        if (extra != null) names.add(extra);
        return zip(names.toArray(String[]::new));
    }
    private static byte[] zip(String... names) throws Exception {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            for (String name : names) {
                String xml = switch (name) {
                    case "[Content_Types].xml" -> "<Types><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/></Types>";
                    case "_rels/.rels", "xl/_rels/workbook.xml.rels" -> "<Relationships/>";
                    case "xl/workbook.xml" -> "<workbook/>";
                    case "xl/worksheets/sheet1.xml" -> "<worksheet/>";
                    default -> "<xml/>";
                };
                zip.putNextEntry(new ZipEntry(name)); zip.write(xml.getBytes(StandardCharsets.UTF_8)); zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
