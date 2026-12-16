
package it.picus.reporting.infrastructure.export;

import it.picus.reporting.api.*;
import it.picus.reporting.application.QuarterlyReportExporter;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
public class DefaultQuarterlyReportExporter
                implements QuarterlyReportExporter {

        private record Row(
                        String section,
                        String reference,
                        String field,
                        String value) {
        }

        @Override
        public ExportedReport export(
                        ReportDetailDto report,
                        String operatorName,
                        Integer revisionNumber,
                        ReportExportFormat format) {

                Objects.requireNonNull(report);
                Objects.requireNonNull(format);

                List<Row> rows = createRows(
                                report,
                                operatorName,
                                revisionNumber);

                String filename = "picus-rendicontazione-"
                                + report.summary().year()
                                + "-Q"
                                + report.summary().quarter()
                                + "-"
                                + report.summary().id()
                                + (revisionNumber == null
                                                ? "-bozza"
                                                : "-rev-" + revisionNumber);

                return switch (format) {

                        case PDF -> new ExportedReport(
                                        filename + ".pdf",
                                        "application/pdf",
                                        createPdf(rows));

                        case CSV -> new ExportedReport(
                                        filename + ".csv",
                                        "text/csv;charset=UTF-8",
                                        createCsv(rows));
                };
        }

        // =============================================
        // PREPARAZIONE DEI DATI
        // =============================================

        private List<Row> createRows(
                        ReportDetailDto report,
                        String operatorName,
                        Integer revisionNumber) {

                List<Row> rows = new ArrayList<>();

                ReportSummaryDto summary = report.summary();

                BeneficiaryStatisticsDto stats = report.statistics();

                String section = "Scheda";

                add(rows, section, "", "Tracciato", "Riepilogo guidato PICUS V34/V35 - non modello ufficiale");
                add(rows, section, "", "ID scheda", summary.id());
                add(rows, section, "", "Operatore", operatorName);
                add(rows, section, "", "ID operatore", summary.operatorId());
                add(rows, section, "", "Anno", summary.year());
                add(rows, section, "", "Trimestre", summary.quarter());
                add(rows, section, "", "Stato corrente", summary.status());

                add(
                                rows,
                                section,
                                "",
                                "Contenuto",
                                revisionNumber == null
                                                ? "BOZZA NON INVIATA"
                                                : "REVISIONE INVIATA " + revisionNumber);

                add(
                                rows, section, "",
                                "Accuratezza confermata",
                                report.accuracyConfirmed() ? "Si" : "No");

                add(rows, section, "", "Nota", report.note());

                section = "Riepilogo";

                add(rows, section, "", "Numero attivita",
                                summary.activityCount());

                long incompleteActivities = report.activities()
                                .stream()
                                .filter(activity -> !activity.hasKnownDuration())
                                .count();

                add(rows, section, "",
                                incompleteActivities == 0
                                                ? "Durata totale in secondi"
                                                : "Durata parziale in secondi",
                                summary.totalDurationSeconds());

                if (incompleteActivities > 0) {

                        add(rows, section, "",
                                        "Attivita incomplete",
                                        incompleteActivities);

                        add(rows, section, "",
                                        "Avvertenza",
                                        "La durata totale non e' definitiva: "
                                                        + "sono presenti orari finali mancanti.");
                }

                add(rows, section, "", "Partecipazioni",
                                summary.totalParticipations());

                section = "Statistiche aggregate";

                add(rows, section, "", "Beneficiari distinti",
                                stats.totalDistinctBeneficiaries());

                add(rows, section, "", "Persone con disabilita",
                                stats.withDisability());

                add(rows, section, "", "Cittadini di paesi terzi",
                                stats.thirdCountryNationals());

                add(rows, section, "", "Stranieri e minoranze",
                                stats.foreignersAndMinorities());

                add(rows, section, "", "Persone senza dimora",
                                stats.homeless());

                add(rows, section, "", "Minori",
                                stats.minors());

                add(rows, section, "", "Adulti 18-64",
                                stats.adults18To64());

                add(rows, section, "", "Anziani 65+",
                                stats.seniors65Plus());

                add(rows, section, "", "Nuclei familiari",
                                stats.familyUnits());

                add(rows, section, "", "Donne", stats.women());
                add(rows, section, "", "Uomini", stats.men());
                add(rows, section, "", "Eta 18-29", stats.adults18To29());
                add(rows, section, "", "Eta 30-64", stats.adults30To64());
                add(rows, section, "", "Eta 65 anni e oltre", stats.seniorsOver65());

                var sheet = stats.sheet();
                if (sheet != null) {
                        String heading = "Scheda operatore";
                        add(rows, heading, "", "Nato a", sheet.birthPlace());
                        add(rows, heading, "", "Il", sheet.birthDate());
                        add(rows, heading, "", "Codice fiscale", sheet.fiscalCode());
                        add(rows, heading, "", "Tipologia operatore", sheet.profession() == null ? null : sheet.profession().label());
                        add(rows, heading, "", "Tipologia contratto", sheet.contract() == null ? null : sheet.contract().label());
                        add(rows, heading, "", "Area livello", sheet.level());
                        add(rows, heading, "", "Costo orario lordo", sheet.hourlyCost());
                        add(rows, heading, "", "Ore prestate nel trimestre", sheet.hoursWorked());
                        add(rows, heading, "", "Nuclei accompagnati ai servizi pubblici", sheet.publicServiceHouseholds());
                        add(rows, heading, "", "Nuclei accompagnati ai servizi privati", sheet.privateServiceHouseholds());
                }

                // Attivita' registrate

                int activityNumber = 0;

                for (ReportActivityDto activity : report.activities()) {

                        String reference = Integer.toString(++activityNumber);

                        section = "Attivita";

                        add(rows, section, reference, "ID attivita",
                                        activity.id());

                        add(rows, section, reference, "Data",
                                        activity.date());

                        add(rows, section, reference, "Ora inizio",
                                        activity.startTime());

                        add(rows, section, reference, "Ora fine",
                                        activity.endTime() == null
                                                        ? "Da completare"
                                                        : activity.endTime());

                        add(rows, section, reference, "ID misura",
                                        activity.measureId());

                        add(rows, section, reference, "Misura",
                                        activity.measureDescription());

                        add(rows, section, reference, "Comune",
                                        activity.municipality());

                        add(rows, section, reference, "Modalita",
                                        activity.mode());

                        add(rows, section, reference, "Origine",
                                        activity.origin());

                        add(rows, section, reference, "Partecipazioni",
                                        activity.beneficiariesCount());

                        add(rows, section, reference, "Tipologia beneficiario",
                                        activity.beneficiaryType());

                        add(rows, section, reference, "ID organizzazione",
                                        activity.organizationId());

                        add(rows, section, reference, "ID richiesta",
                                        activity.requestId());

                        add(rows, section, reference, "ID appuntamento",
                                        activity.appointmentId());
                }

                // Storico delle verifiche

                for (ReportReviewDto review : report.reviews()) {

                        String reference = Integer.toString(
                                        review.revisionNumber());

                        section = "Verifica revisione";

                        add(rows, section, reference, "Esito",
                                        review.outcome());

                        add(rows, section, reference, "Revisore",
                                        review.reviewerUsername());

                        add(rows, section, reference, "Data verifica",
                                        review.reviewedAt());

                        add(rows, section, reference, "Motivo correzione",
                                        review.correctionReason());
                }

                return List.copyOf(rows);
        }

        private void add(
                        List<Row> rows,
                        String section,
                        String reference,
                        String field,
                        Object value) {

                rows.add(new Row(
                                section,
                                reference,
                                field,
                                Objects.toString(value, "")));
        }

        // =============================================
        // GENERAZIONE CSV
        // =============================================

        private byte[] createCsv(List<Row> rows) {

                StringBuilder csv = new StringBuilder();

                // BOM UTF-8 per compatibilita' con Excel
                csv.append('\uFEFF');

                csv.append(
                                "sezione;riferimento;campo;valore\r\n");

                for (Row row : rows) {

                        csv.append(csvCell(row.section()))
                                        .append(';')
                                        .append(csvCell(row.reference()))
                                        .append(';')
                                        .append(csvCell(row.field()))
                                        .append(';')
                                        .append(csvCell(row.value()))
                                        .append("\r\n");
                }

                return csv.toString()
                                .getBytes(StandardCharsets.UTF_8);
        }

        private String csvCell(String value) {

                // Neutralizzazione delle formule Excel.

                String trimmed = value.stripLeading();

                if (!value.isEmpty()
                                && (value.startsWith("\t")
                                                || value.startsWith("\r")
                                                || value.startsWith("\n")
                                                || (!trimmed.isEmpty()
                                                                && "=+-@".indexOf(
                                                                                trimmed.charAt(0)) >= 0))) {

                        value = "'" + value;
                }

                return "\"" + value.replace("\"", "\"\"") + "\"";
        }

        // =============================================
        // GENERAZIONE PDF
        // =============================================

        private byte[] createPdf(List<Row> rows) {

                try (PDDocument document = new PDDocument();
                                ByteArrayOutputStream output = new ByteArrayOutputStream()) {

                        document.getDocumentInformation()
                                        .setTitle("PICUS - Rendicontazione trimestrale");

                        PDFont regular = new PDType1Font(
                                        Standard14Fonts.FontName.HELVETICA);

                        PDFont bold = new PDType1Font(
                                        Standard14Fonts.FontName.HELVETICA_BOLD);

                        List<String> lines = new ArrayList<>();

                        String previousGroup = null;

                        for (Row row : rows) {

                                String group = row.section()
                                                + (row.reference().isEmpty()
                                                                ? ""
                                                                : " " + row.reference());

                                if (!group.equals(previousGroup)) {

                                        lines.add("");
                                        lines.add(group.toUpperCase(
                                                        java.util.Locale.ROOT));
                                        previousGroup = group;
                                }

                                String value = row.value().isEmpty()
                                                ? "Non dichiarato / non applicabile"
                                                : row.value();

                                String line = pdfSafeText(
                                                regular,
                                                row.field() + ": " + value);

                                lines.addAll(wrap(regular, line));
                        }

                        // Paginazione automatica.

                        int linesPerPage = 47;

                        for (int offset = 0; offset < lines.size(); offset += linesPerPage) {

                                PDPage page = new PDPage(PDRectangle.A4);

                                document.addPage(page);

                                try (PDPageContentStream stream = new PDPageContentStream(
                                                document, page)) {

                                        stream.beginText();
                                        stream.setFont(bold, 16);

                                        stream.newLineAtOffset(45, 795);

                                        stream.showText(
                                                        "PICUS - Rendicontazione trimestrale");

                                        stream.endText();

                                        stream.beginText();
                                        stream.setFont(regular, 10);
                                        stream.setLeading(14);
                                        stream.newLineAtOffset(45, 755);

                                        int limit = Math.min(
                                                        offset + linesPerPage,
                                                        lines.size());

                                        for (int i = offset; i < limit; i++) {

                                                stream.showText(lines.get(i));
                                                stream.newLine();
                                        }

                                        stream.endText();

                                        stream.beginText();
                                        stream.setFont(regular, 9);
                                        stream.newLineAtOffset(45, 35);

                                        stream.showText(
                                                        "PICUS - Pagina "
                                                                        + document.getNumberOfPages());

                                        stream.endText();
                                }
                        }

                        document.save(output);

                        return output.toByteArray();

                } catch (IOException exception) {

                        throw new IllegalStateException(
                                        "Impossibile generare il PDF",
                                        exception);
                }
        }

        // Gestione dei caratteri non supportati
        // dal font PDF standard.

        private String pdfSafeText(
                        PDFont font,
                        String value) throws IOException {

                StringBuilder result = new StringBuilder();

                for (int codePoint : value.codePoints().toArray()) {

                        if (Character.isISOControl(codePoint)) {

                                result.append(' ');
                                continue;
                        }

                        String character = new String(
                                        Character.toChars(codePoint));

                        try {

                                font.getStringWidth(character);
                                result.append(character);

                        } catch (IllegalArgumentException exception) {

                                result.append("[U+")
                                                .append(
                                                                Integer.toHexString(codePoint)
                                                                                .toUpperCase(
                                                                                                java.util.Locale.ROOT))
                                                .append(']');
                        }
                }

                return result.toString();
        }

        // Evita che le righe superino
        // la larghezza utile della pagina.

        private List<String> wrap(
                        PDFont font,
                        String value) throws IOException {

                List<String> result = new ArrayList<>();

                StringBuilder line = new StringBuilder();

                float width = 0;

                for (int codePoint : value.codePoints().toArray()) {

                        String character = new String(
                                        Character.toChars(codePoint));

                        float characterWidth = font.getStringWidth(character)
                                        / 1000f * 10f;

                        if (width + characterWidth > 500
                                        && !line.isEmpty()) {

                                result.add(line.toString());

                                line.setLength(0);

                                width = 0;
                        }

                        line.append(character);

                        width += characterWidth;
                }

                result.add(line.toString());

                return result;
        }
}
