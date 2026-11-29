
package it.picus.reporting.api;

import java.util.List;
import java.util.UUID;

public interface QuarterlyReportUseCases {

    // OPERATORE - Creazione scheda

    ReportSummaryDto createDraft(
            int year,
            int quarter
    );

    // OPERATORE - Elenco delle proprie schede

    List<ReportSummaryDto> listMine();

    // OPERATORE - Dettaglio della propria scheda

    ReportDetailDto getMine(
            UUID reportId
    );

    // OPERATORE - Salvataggio bozza

    ReportDetailDto saveDraft(
            UUID reportId,
            SaveQuarterlyReportCommand command
    );

    // OPERATORE - Appuntamenti disponibili per l'importazione

    List<CompletedActivityDto> listImportableActivities(
            UUID reportId
    );

    // OPERATORE - Importazione degli appuntamenti selezionati

    ImportResultDto importActivities(
             UUID reportId,
             ImportActivitiesCommand command
    );

    // OPERATORE - Invio o reinvio

    ReportDetailDto submit(
            UUID reportId,
            long expectedVersion,
            boolean accuracyConfirmed
    );

    // BANCO - Elenco rendicontazioni

    List<ReportInboxItemDto> listReceived(
            ReportFilter filter
    );

    // BANCO - Dettaglio ultima revisione inviata

    ReportDetailDto getReceived(
            UUID reportId
    );

    // OPERATORE / BANCO - Storico revisioni

    List<ReportRevisionDto> listRevisions(
            UUID reportId
    );

    // BANCO - Presa in carico

    ReportSummaryDto startReview(
            UUID reportId,
            long expectedVersion
    );

    // BANCO - Richiesta di correzione

    ReportSummaryDto returnForCorrection(
            UUID reportId,
            long expectedVersion,
            CorrectionReason reason
    );

    // BANCO - Verifica definitiva

    ReportSummaryDto verify(
            UUID reportId,
            long expectedVersion
    );

    // OPERATORE / BANCO - Esportazione della scheda

   ExportedReport export(
            UUID reportId,
            ReportExportFormat format
   );
}
