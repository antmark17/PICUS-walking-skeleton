package it.picus.web;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/** Presentation-only Italian labels. Never use these labels as command values. */
public final class PicusUi {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ITALIAN);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALIAN);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy, HH:mm", Locale.ITALIAN);
    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final Map<String, String> LABELS = Map.ofEntries(
        Map.entry("MONDAY", "Lunedì"),
        Map.entry("TUESDAY", "Martedì"),
        Map.entry("WEDNESDAY", "Mercoledì"),
        Map.entry("THURSDAY", "Giovedì"),
        Map.entry("FRIDAY", "Venerdì"),
        Map.entry("SATURDAY", "Sabato"),
        Map.entry("SUNDAY", "Domenica"),
        Map.entry("IN_PERSON", "In presenza"),
        Map.entry("REMOTE", "Da remoto"),
        Map.entry("PENDING_APPROVAL", "In attesa di approvazione"),
        Map.entry("APPROVED", "Approvata"),
        Map.entry("REJECTED", "Rifiutata"),
        Map.entry("SUSPENDED", "Sospesa"),
        Map.entry("PENDING", "In attesa di risposta"),
        Map.entry("ACCEPTED", "Accettata"),
        Map.entry("DECLINED", "Rifiutata"),
        Map.entry("WITHDRAWN", "Ritirata"),
        Map.entry("CLOSED", "Chiusa"),
        Map.entry("PENDING_CONFIRMATION", "Da confermare"),
        Map.entry("CONFIRMED", "Confermato"),
        Map.entry("PUBLISHED", "Pubblicato"),
        Map.entry("PERFORMED", "Prestazione verificata"),
        Map.entry("CANCELLED", "Annullato"),
        Map.entry("SUPERSEDED", "Riprogrammato"),
        Map.entry("OPEN", "Aperta"),
        Map.entry("RESOLVED", "Risolta"),
        Map.entry("DISMISSED", "Respinta"),
        Map.entry("RESCHEDULE", "Riprogrammazione"),
        Map.entry("CANCEL", "Annullamento"),
        Map.entry("PROVIDER_UNAVAILABLE", "Erogatore indisponibile"),
        Map.entry("SCHEDULE_ISSUE", "Problema di orario"),
        Map.entry("LOCATION_OR_CONTACT_ISSUE", "Problema di luogo o contatto"),
        Map.entry("OPT_WITHDRAWAL", "Rinuncia OPT"),
        Map.entry("BANCO_OPERATIONAL_REVIEW", "Verifica operativa del Banco"),
        Map.entry("AVAILABILITY_RECHECK", "Nuova verifica della disponibilità"),
        Map.entry("BANCO_REASSESSMENT", "Rivalutazione del Banco"),
        Map.entry("CANNOT_TAKE_ASSIGNMENT", "Impossibile assumere l’incarico"),
        Map.entry("NO_RESPONSE", "Nessuna risposta"),
        Map.entry("NO_SHOW", "Mancata presentazione"),
        Map.entry("OFFER_CHANGED", "Offerta modificata"),
        Map.entry("REQUEST_CANCELLED", "Richiesta annullata"),
        Map.entry("REQUEST_COMPLETED", "Richiesta completata"),
        Map.entry("SCHEDULE_NOT_COMPATIBLE", "Orari incompatibili"),
        Map.entry("FOLLOW_RECOMMENDATION", "Erogatore consigliato"),
        Map.entry("BANCO_OPERATIONAL_CHOICE", "Scelta operativa del Banco"),
        Map.entry("BANCO_SUSPENSION", "Sospensione del Banco"),
        Map.entry("CAPACITY_NOT_CONFIRMED", "Capacità non confermata"),
        Map.entry("DETAILS_TO_REVIEW", "Dati da rivedere"),
        Map.entry("PERFORMANCE_VERIFIED", "Prestazione verificata"),
        Map.entry("SCHEDULE_REPLAN", "Riprogrammazione"),
        Map.entry("MEASURE_NO_LONGER_NEEDED", "Misura non più necessaria"),
        Map.entry("NO_SUITABLE_PROVIDER", "Nessun erogatore idoneo"),
        Map.entry("APPOINTMENT_CANCELLED", "Appuntamento annullato"),
        Map.entry("ASSIGNMENT_REVOKED", "Incarico revocato"),
        Map.entry("DETAILS_REVISED", "Dettagli aggiornati"),
        Map.entry("DUPLICATE_SIGNAL", "Segnalazione duplicata"),
        Map.entry("NO_CHANGE_NEEDED", "Modifica non necessaria"),
        Map.entry("REQUEST_SUBMITTED", "Richiesta inviata al Banco"),
        Map.entry("PROCESSING_STARTED", "Elaborazione avviata"),
        Map.entry("PROPOSAL_ACCEPTED", "Proposta accettata"),
        Map.entry("PROPOSAL_CREATED", "Proposta inviata"),
        Map.entry("PROPOSAL_DECLINED", "Proposta rifiutata"),
        Map.entry("PROPOSAL_WITHDRAWN", "Proposta ritirata"),
        Map.entry("APPOINTMENT_CHANGE_DISMISSED", "Segnalazione respinta"),
        Map.entry("APPOINTMENT_CHANGE_REPORTED", "Segnalazione inviata"),
        Map.entry("APPOINTMENT_CHANGE_RESOLVED", "Segnalazione risolta"),
        Map.entry("APPOINTMENT_CONFIRMED", "Appuntamento confermato"),
        Map.entry("APPOINTMENT_CREATED", "Appuntamento programmato"),
        Map.entry("APPOINTMENT_DETAILS_UPDATED", "Dettagli appuntamento aggiornati"),
        Map.entry("APPOINTMENT_PERFORMED", "Prestazione verificata"),
        Map.entry("APPOINTMENT_PUBLISHED", "Appuntamento pubblicato"),
        Map.entry("APPOINTMENT_SUPERSEDED", "Appuntamento riprogrammato"),
        Map.entry("ASSIGNMENT_CLOSED", "Incarico chiuso"),
        Map.entry("REQUEST_REJECTED", "Richiesta rifiutata"),
        Map.entry("SEARCH_CYCLE_RESTARTED", "Ricerca riavviata"),
        Map.entry("SEARCH_CYCLE_STARTED", "Ricerca avviata"),
        Map.entry("SEARCH_REOPENED", "Ricerca riaperta"),
        Map.entry("BOZZA", "Bozza"),
        Map.entry("INVIATA", "Inviata"),
        Map.entry("IN_VERIFICA", "In verifica"),
        Map.entry("DA_CORREGGERE", "Da correggere"),
        Map.entry("VERIFICATA", "Verificata"),
        Map.entry("ATTIVITA_INCOMPLETE", "Attività incomplete"),
        Map.entry("DATI_ATTIVITA_DA_CORREGGERE", "Dati attività da correggere"),
        Map.entry("STATISTICHE_INCOERENTI", "Statistiche incoerenti"),
        Map.entry("STATISTICHE_INCOMPLETE", "Statistiche incomplete"),
        Map.entry("DATI_AGGREGATI_DA_REGISTRI", "Dati aggregati da registri"),
        Map.entry("DATI_AGGREGATI_DA_RIEPILOGHI", "Dati aggregati da riepiloghi"),
        Map.entry("INDIVIDUAL", "Individuale"),
        Map.entry("FAMILY", "Familiare"),
        Map.entry("COLLECTIVE", "Collettiva"),
        Map.entry("SAME_MUNICIPALITY", "Stesso comune"),
        Map.entry("ADJACENT_MUNICIPALITY", "Comune confinante"),
        Map.entry("OTHER_MUNICIPALITY", "Altro comune"),
        Map.entry("OPT_OFFERS", "Offerte OPT"),
        Map.entry("PROGRAM_OPERATOR_OFFERS", "Offerte dei professionisti"),
        Map.entry("PICUS_REMOTE_OFFERS", "Offerte PICUS da remoto"),
        Map.entry("PROVIDER_WORKLOAD", "Carico degli erogatori"),
        Map.entry("SEARCH_ATTEMPTS", "Storico delle ricerche"),
        Map.entry("DA_VALUTARE", "Da valutare"),
        Map.entry("IN_ELABORAZIONE", "In elaborazione"),
        Map.entry("COMPLETATA", "Completata"),
        Map.entry("ANNULLATA", "Annullata"),
        Map.entry("RIFIUTATA", "Rifiutata")
    );

    public String label(Object value) {
        if (value == null) return "—";
        String key = value instanceof Enum<?> e ? e.name() : value.toString();
        return LABELS.getOrDefault(key, key);
    }

    public String modes(Collection<?> modes) {
        if (modes == null || modes.isEmpty()) return "Non indicata";
        return modes.stream().map(this::label).sorted().collect(Collectors.joining(" · "));
    }

    public String date(Object value) {
        return value instanceof LocalDate d ? DATE.format(d) : "—";
    }

    public String time(Object value) {
        return value instanceof LocalTime t ? TIME.format(t) : "—";
    }

    public String dateTime(Object value) {
        if (value instanceof Instant t) return DATE_TIME.format(t.atZone(ROME));
        if (value instanceof OffsetDateTime t) return DATE_TIME.format(t.atZoneSameInstant(ROME));
        if (value instanceof ZonedDateTime t) return DATE_TIME.format(t.withZoneSameInstant(ROME));
        if (value instanceof LocalDateTime t) return DATE_TIME.format(t);
        return "—";
    }

    /** Keep actual historic non-zero seconds rather than silently rounding a submitted value. */
    public String minuteInput(Object value) {
        if (value == null) return "";
        return value.toString().replaceFirst("([0-9]{2}:[0-9]{2}):00(?:\\.0+)?$", "$1");
    }

    public String minuteStep(Object value) {
        if (value == null) return "60";
        String s = minuteInput(value);
        return s.matches(".*(?:T|^)[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\\.[0-9]+)?$") ? "any" : "60";
    }

    /** Names shown for the six internal municipality records kept for historical data; identifiers are unchanged. */
    public String municipality(String name) {
        if (name == null) return "—";
        return switch (name) {
            case "Comune demo centrale", "DEMO-CENTRE", "Comune A (demo)" -> "Vico Equense";
            case "Comune demo confinante", "DEMO-NEIGHBOR", "Comune B (demo)" -> "Castellammare di Stabia";
            case "Comune demo esterno", "DEMO-OUTSIDE", "Comune C (demo)" -> "Gragnano";
            case "DEMO-D", "Comune D (demo)" -> "Pompei";
            case "DEMO-E", "Comune E (demo)" -> "Scafati";
            case "DEMO-F", "Comune F (demo)" -> "Angri";
            default -> name;
        };
    }

    /** Readable label, not a replacement identifier or an official ISTAT code. */
    public String municipalityCodeLabel(String code) {
        if (code == null) return "—";
        return switch (code) {
            case "DEMO-CENTRE" -> "Senza codice ISTAT";
            case "DEMO-NEIGHBOR" -> "Senza codice ISTAT";
            case "DEMO-OUTSIDE" -> "Senza codice ISTAT";
            case "DEMO-D" -> "Senza codice ISTAT";
            case "DEMO-E" -> "Senza codice ISTAT";
            case "DEMO-F" -> "Senza codice ISTAT";
            default -> code;
        };
    }
}
