package it.picus.geocoding.application;

import it.picus.anncsu.api.AddressResolution;
import it.picus.anncsu.api.MatchQuality;
import it.picus.anncsu.api.ResolutionStatus;
import it.picus.geocoding.api.LocatedAddress;
import it.picus.geocoding.api.OrganizationLocation;
import java.util.ArrayList;
import java.util.List;

/**
 * What the browser may learn about a verification: recognition and position precision, in plain words.
 * Never carries coordinates, confidence values or provider details.
 *
 * @param state UI state: {@code recognized}, {@code approximate}, {@code ambiguous}, {@code unverified}
 * @param recognition {@code RECOGNIZED}, {@code PARTIAL}, {@code AMBIGUOUS}, {@code NOT_RECOGNIZED}, {@code UNAVAILABLE}
 * @param position {@code EXACT}, {@code APPROXIMATE}, {@code NONE}
 */
public record AddressVerification(String state, String recognition, String position, String message, List<Suggestion> suggestions) {

    /** @param kind municipality | street | civic; {@code value} is what to put into the field. */
    public record Suggestion(String kind, String label, String value, String detail, String province) {}

    public static AddressVerification idle(String message) {
        return new AddressVerification("unverified", "NOT_RECOGNIZED", "NONE", message, List.of());
    }

    /** Initial state of a saved address, rebuilt from the stored (server-verified) location. */
    public static AddressVerification fromStored(OrganizationLocation l) {
        switch (l.status()) {
            case LOCATED:
                return new AddressVerification("recognized", "RECOGNIZED", "EXACT", "Posizione precisa.", List.of());
            case LOCATED_APPROXIMATE:
                return new AddressVerification("approximate", "PARTIAL", "APPROXIMATE", "Posizione approssimativa.", List.of());
            case NEEDS_CONFIRMATION:
                return new AddressVerification("ambiguous", "AMBIGUOUS", "NONE", "Più indirizzi corrispondono: modifica e scegli un suggerimento.", List.of());
            default:
                if ("RESOLVED_NO_COORDINATES".equals(l.anncsuStatus())) {
                    return new AddressVerification("recognized", "RECOGNIZED", "NONE",
                            "Indirizzo riconosciuto, posizione non ancora disponibile.", List.of());
                }
                return idle("Puoi salvarlo comunque.");
        }
    }

    public static AddressVerification from(LocatedAddress l) {
        AddressResolution a = l.anncsu();
        ResolutionStatus s = a == null ? null : a.status();
        boolean anncsuKnows = s == ResolutionStatus.RESOLVED || s == ResolutionStatus.RESOLVED_NO_COORDINATES;
        switch (l.status()) {
            case LOCATED:
                return new AddressVerification("recognized", "RECOGNIZED", "EXACT", "Posizione precisa.", List.of());
            case LOCATED_APPROXIMATE:
                return new AddressVerification("approximate", anncsuKnows ? "RECOGNIZED" : "PARTIAL", "APPROXIMATE",
                        anncsuKnows ? "Indirizzo riconosciuto, posizione approssimativa."
                                : "Posizione approssimativa: individuata la zona, non il numero civico.", List.of());
            case NEEDS_CONFIRMATION:
                boolean partial = a != null && a.streetMatch() == MatchQuality.PARTIAL;
                return new AddressVerification("ambiguous", "AMBIGUOUS", "NONE",
                        partial ? "Strada non trovata con questo nome: forse intendevi una di queste." : ambiguityMessage(s), suggestions(a));
            default:
                if (s == ResolutionStatus.RESOLVED_NO_COORDINATES) {
                    return new AddressVerification("recognized", "RECOGNIZED", "NONE",
                            "Indirizzo riconosciuto, posizione non ancora disponibile.", List.of());
                }
                return new AddressVerification("unverified", s == ResolutionStatus.ARCHIVE_UNAVAILABLE ? "UNAVAILABLE" : "NOT_RECOGNIZED",
                        "NONE", unverifiedMessage(s), suggestions(a));
        }
    }

    private static String ambiguityMessage(ResolutionStatus s) {
        if (s == ResolutionStatus.AMBIGUOUS_MUNICIPALITY) return "Più comuni corrispondono: scegli quello corretto.";
        if (s == ResolutionStatus.AMBIGUOUS_CIVIC) return "Indica anche l'esponente del civico (ad esempio 12/A).";
        return "Più strade corrispondono: scegli quella corretta.";
    }

    private static String unverifiedMessage(ResolutionStatus s) {
        if (s == null) return "Puoi salvarlo comunque.";
        return switch (s) {
            case MUNICIPALITY_NOT_FOUND -> "Comune non riconosciuto. Controlla il nome o scegli un suggerimento.";
            case INVALID_INPUT -> "Indirizzo incompleto o civico non valido.";
            case ARCHIVE_UNAVAILABLE -> "Verifica non disponibile: puoi salvare comunque.";
            default -> "Puoi salvarlo comunque.";
        };
    }

    private static List<Suggestion> suggestions(AddressResolution a) {
        List<Suggestion> out = new ArrayList<>();
        if (a == null) return out;
        a.municipalityCandidates().forEach(m -> out.add(new Suggestion("municipality", m.name(), m.name(),
                m.provinceName() == null ? null : "Provincia di " + m.provinceName(), m.provinceCode())));
        a.streetCandidates().forEach(st -> out.add(new Suggestion("street", st.name(), st.name(), st.locality(), null)));
        a.civicCandidates().forEach(c -> out.add(new Suggestion("civic", c.label(), c.label(), null, null)));
        return out;
    }
}
