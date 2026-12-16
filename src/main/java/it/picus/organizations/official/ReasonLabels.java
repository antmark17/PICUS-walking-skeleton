package it.picus.organizations.official;

import it.picus.geocoding.api.OrganizationLocation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Plain-Italian wording of the machine-readable reason stored with a location. */
final class ReasonLabels {

    private static final Map<String, String> ANNCSU = Map.of(
            "STREET_NOT_FOUND", "strada non trovata in ANNCSU",
            "CIVIC_NOT_FOUND", "civico non corrispondente in ANNCSU",
            "AMBIGUOUS_STREET", "ambiguita': piu' strade corrispondono",
            "AMBIGUOUS_CIVIC", "ambiguita' sul civico",
            "AMBIGUOUS_MUNICIPALITY", "ambiguita' sul comune",
            "MUNICIPALITY_NOT_FOUND", "comune non coperto da ANNCSU",
            "RESOLVED_NO_COORDINATES", "coordinate mancanti in ANNCSU",
            "INVALID_INPUT", "indirizzo incompleto");
    private static final Map<String, String> GEOAPIFY = Map.of(
            "NOT_FOUND", "indirizzo non trovato dal provider",
            "LOW_CONFIDENCE", "risultato scartato per affidabilita' insufficiente",
            "REJECTED", "comune/provincia o strada non corrispondenti",
            "AMBIGUOUS", "ambiguita': posizioni plausibili e distanti",
            "INVALID_REQUEST", "richiesta non valida",
            "API_KEY_MISSING", "errore temporaneo: chiave Geoapify non configurata",
            "QUOTA_EXHAUSTED", "errore temporaneo: quota giornaliera esaurita",
            "TIMEOUT", "errore temporaneo del provider: timeout",
            "UNAVAILABLE", "errore temporaneo del provider: non disponibile");

    private ReasonLabels() {}

    static String describe(OrganizationLocation l) {
        String code = l.reason();
        if (l.needsRetry() && (code == null || code.isBlank())) {
            return "errore temporaneo del provider: " + l.anncsuStatus().substring(OrganizationLocation.RETRY_PREFIX.length());
        }
        if (code == null || code.isBlank()) return "motivo non registrato (valutazione precedente)";
        if ("INCOMPLETE".equals(code)) return "indirizzo incompleto";
        List<String> out = new ArrayList<>();
        for (String part : code.split("\\|")) {
            if (part.startsWith("ANNCSU:")) out.add(ANNCSU.getOrDefault(part.substring(7), part.substring(7)));
            else if (part.startsWith("GEOAPIFY:")) out.add(GEOAPIFY.getOrDefault(part.substring(9), part.substring(9)));
            else if (part.startsWith("INFO:")) out.add(part.substring(5));
            else if (!part.isBlank()) out.add("(" + part + ")");
        }
        return String.join("; ", out);
    }
}
