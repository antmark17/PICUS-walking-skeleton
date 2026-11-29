package it.picus.reporting.application;

import it.picus.reporting.api.ExportedReport;
import it.picus.reporting.api.ReportDetailDto;
import it.picus.reporting.api.ReportExportFormat;

public interface QuarterlyReportExporter {

    ExportedReport export(
            ReportDetailDto report,
            String operatorName,
            Integer revisionNumber,
            ReportExportFormat format
    );
}