package it.picus.reporting.api;

import it.picus.requests.domain.RequestStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * US-REP-01/02/03 (estensione scelta dal team, non approvata dal committente): aggregati sulle richieste
 * PICUS. Distinti dalle schede trimestrali degli operatori e dalla Sezione 1 delle OPT.
 */
public interface ActivitySummaryUseCases {
    enum ProviderCategory {
        OPT("OPT erogatrice"), OPERATORE_INTERNO("Operatore interno al Banco"),
        OPERATORE_ESTERNO("Operatore esterno pagato dal Banco"), CENTRO_PICUS("Centro PICUS da remoto"),
        NON_ASSEGNATA("Non assegnata");

        private final String label;

        ProviderCategory(String label) { this.label = label; }

        public String label() { return label; }
    }

    record Filter(LocalDate from, LocalDate to, RequestStatus status, UUID measureId, String municipalityCode,
            ProviderCategory category) {
        public static Filter all() { return new Filter(null, null, null, null, null, null); }
    }

    /** @param registered richieste registrate; @param completed quelle confermate come svolte dal Banco */
    record Row(String label, long registered, long completed) {}

    record Option(String value, String label) {}

    record Summary(long registered, long completed, List<Row> byStatus, List<Row> byMeasure,
            List<Row> byMunicipality, List<Row> byProvider, List<Option> measures, List<Option> municipalities) {}

    Summary summarise(Filter filter);

    /** Gli stessi aggregati e filtri della vista, in CSV (separatore ';', UTF-8 con BOM). */
    String exportCsv(Filter filter);
}
