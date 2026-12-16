package it.picus.reporting.infrastructure.export;

import it.picus.reporting.api.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class QuarterlyReportV35ExportTest {
    @Test void legacyExportsIncludeNewDemographicsAndExplicitTrace() throws Exception {
        var now = Instant.parse("2026-01-01T10:00:00Z");
        var summary = new ReportSummaryDto(UUID.randomUUID(), UUID.randomUUID(), 2025, 4, ReportStatus.BOZZA, 0L,
                now, now, 0, 0, 0, 10);
        var counts = new BeneficiaryStatisticsDto(10, 4, 5, 6, 2, 2, null, null, null, 6, 4, 3, 4, 1);
        var report = new ReportDetailDto(summary, List.of(), counts, false, null, List.of());
        var exporter = new DefaultQuarterlyReportExporter();
        var csv = new String(exporter.export(report, "Operatore Test", null, ReportExportFormat.CSV).content(), StandardCharsets.UTF_8);
        assertTrue(csv.contains("\"Donne\";\"6\""));
        assertTrue(csv.contains("\"Uomini\";\"4\""));
        assertTrue(csv.contains("\"Eta 65 anni e oltre\";\"1\""));
        assertTrue(csv.contains("non modello ufficiale"));
        try (var pdf = Loader.loadPDF(exporter.export(report, "Operatore Test", null, ReportExportFormat.PDF).content())) {
            String content = new PDFTextStripper().getText(pdf);
            assertTrue(content.contains("Donne: 6"));
            assertTrue(content.contains("Eta 65 anni e oltre: 1"));
        }
    }
}
