package it.picus.anncsu.application;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure text normalisation shared by the importer and the search service (so both sides always agree). */
public final class AddressNormalizer {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^A-Z0-9]+");
    private static final Pattern CIVIC = Pattern.compile("^(\\d{1,5})(?:[\\s/\\-.,]*([A-Z0-9]{1,8}))?$");
    private static final Pattern SNC = Pattern.compile("^S\\s?N\\s?C$|^SENZA\\s+NUMERO.*$");

    private static final Map<String, String> PAIRS = Map.of(
            "P ZZA", "PIAZZA", "P ZA", "PIAZZA", "V LE", "VIALE", "C SO", "CORSO",
            "L GO", "LARGO", "V LO", "VICOLO", "P LE", "PIAZZALE");
    private static final Map<String, String> SINGLES = Map.ofEntries(
            Map.entry("PZZA", "PIAZZA"), Map.entry("PZA", "PIAZZA"), Map.entry("CSO", "CORSO"),
            Map.entry("VLE", "VIALE"), Map.entry("LGO", "LARGO"), Map.entry("VLO", "VICOLO"),
            Map.entry("PLE", "PIAZZALE"), Map.entry("STR", "STRADA"), Map.entry("LOC", "LOCALITA"),
            Map.entry("FRAZ", "FRAZIONE"), Map.entry("TRAV", "TRAVERSA"));

    /** Generic street types, used to recognise a name typed without it. */
    public static final Set<String> STREET_TYPES = Set.of(
            "VIA", "VIALE", "VICO", "VICOLO", "PIAZZA", "PIAZZALE", "PIAZZETTA", "CORSO", "LARGO", "STRADA",
            "CONTRADA", "LOCALITA", "TRAVERSA", "FRAZIONE", "RIONE", "PARCO", "CALATA", "DISCESA", "SALITA",
            "RAMPA", "LUNGOMARE", "BORGO", "STRADONE", "CUPA", "GALLERIA", "RIVIERA", "SPIAZZO");
    private static final Set<String> STOPWORDS = Set.of(
            "DI", "DEL", "DELLA", "DELLE", "DEI", "DEGLI", "DELL", "DELLO", "D", "DA", "E", "A", "AL", "ALLA",
            "ALLE", "AI", "AGLI", "IN", "LA", "LE", "IL", "LO", "L", "DE");
    private static final Set<String> SAINTS = Set.of("SAN", "SANT", "SANTA", "SANTO", "SANTI");

    private AddressNormalizer() {}

    /** Upper-case, accent-less, punctuation/apostrophes to blanks, street-type abbreviations expanded. */
    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = DIACRITICS.matcher(Normalizer.normalize(raw, Normalizer.Form.NFD)).replaceAll("");
        s = NON_ALNUM.matcher(s.toUpperCase(Locale.ROOT)).replaceAll(" ").trim();
        if (s.isEmpty()) return "";
        List<String> in = List.of(s.split(" "));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < in.size(); i++) {
            String t = in.get(i);
            if (i + 1 < in.size()) {
                String merged = PAIRS.get(t + " " + in.get(i + 1));
                if (merged != null) { out.add(merged); i++; continue; }
            }
            String single = SINGLES.get(t);
            if (single != null) t = single;
            else if (i == 0 && t.equals("V")) t = "VIA";
            out.add(t);
        }
        return String.join(" ", out);
    }

    public static String compact(String normalized) { return normalized.replace(" ", ""); }

    public static List<String> tokens(String normalized) {
        return normalized.isEmpty() ? List.of() : List.of(normalized.split(" "));
    }

    public static boolean isStopword(String token) { return STOPWORDS.contains(token); }

    public static boolean isStreetType(String token) { return STREET_TYPES.contains(token); }

    /** A query token equals the stored token, or is the abbreviation "S" for any form of "San/Santa/Sant'". */
    public static boolean tokenEquals(String queryToken, String storedToken) {
        return queryToken.equals(storedToken) || (queryToken.equals("S") && SAINTS.contains(storedToken));
    }

    /**
     * Like {@link #sameName} but tolerant of what people really write: initials for given names ("G. DI VITTORIO" for
     * "Giuseppe Di Vittorio") and one or two typos in long words. The longer name may carry up to two extra words (a given name); never used to pick between candidates.
     */
    public static boolean similarName(String a, String b) {
        if (sameName(a, b)) return true;
        List<String> ta = tokens(normalize(a)).stream().filter(t -> !isStopword(t) && !isStreetType(t)).toList();
        List<String> tb = tokens(normalize(b)).stream().filter(t -> !isStopword(t) && !isStreetType(t)).toList();
        if (ta.isEmpty() || tb.isEmpty() || Math.abs(ta.size() - tb.size()) > 2) return false;
        // every word of the shorter name must find a distinct counterpart in the longer one (a given name may be missing)
        List<String> shorter = ta.size() <= tb.size() ? ta : tb, longer = shorter == ta ? tb : ta;
        int d = AnncsuAddressService.fuzzyDistance(shorter, longer), e = AnncsuAddressService.fuzzyDistance(longer, shorter);
        return (d >= 0 && d <= 2) || (ta.size() == tb.size() && e >= 0 && e <= 2);
    }

    /**
     * True when two names denote the same street/municipality: equal after normalisation, equal ignoring spaces,
     * or equal word by word ignoring street types ("VIA") and articles/prepositions, with "S" = San/Santa/Sant.
     */
    public static boolean sameName(String a, String b) {
        String na = normalize(a), nb = normalize(b);
        if (na.isEmpty() || nb.isEmpty()) return false;
        if (na.equals(nb) || compact(na).equals(compact(nb))) return true;
        List<String> ta = significantTokens(na), tb = significantTokens(nb);
        if (ta.isEmpty() || ta.size() != tb.size()) return false;
        for (int i = 0; i < ta.size(); i++) {
            if (!tokenEquals(ta.get(i), tb.get(i)) && !tokenEquals(tb.get(i), ta.get(i))) return false;
        }
        return true;
    }

    private static List<String> significantTokens(String normalized) {
        return tokens(normalized).stream().filter(t -> !isStopword(t) && !isStreetType(t)).toList();
    }

    /** Exponent as stored in ANNCSU: letters and digits only, upper case. */
    public static String normalizeExponent(String raw) {
        if (raw == null) return "";
        return NON_ALNUM.matcher(DIACRITICS.matcher(Normalizer.normalize(raw, Normalizer.Form.NFD)).replaceAll("")
                .toUpperCase(Locale.ROOT)).replaceAll("");
    }

    /** @param number civic number ({@code 0} for "senza numero civico") */
    public record ParsedCivic(int number, String exponent) {
        public String label() {
            if (exponent.equals("SNC")) return "SNC";
            return exponent.isEmpty() ? Integer.toString(number) : number + "/" + exponent;
        }
    }

    /** Parses "12", "12a", "12/A", "12 bis", "12-B", "SNC", "s.n.c."; returns {@code null} when unparseable. */
    public static ParsedCivic parseCivic(String raw) {
        if (raw == null) return null;
        String s = DIACRITICS.matcher(Normalizer.normalize(raw, Normalizer.Form.NFD)).replaceAll("")
                .toUpperCase(Locale.ROOT).replaceAll("\\s*\\.\\s*", ".").trim();
        String letters = s.replace(".", "");
        if (SNC.matcher(s.replace(".", " ").trim()).matches() || SNC.matcher(letters).matches()) {
            return new ParsedCivic(0, "SNC");
        }
        Matcher m = CIVIC.matcher(s);
        if (!m.matches()) return null;
        return new ParsedCivic(Integer.parseInt(m.group(1)), m.group(2) == null ? "" : m.group(2));
    }
}
