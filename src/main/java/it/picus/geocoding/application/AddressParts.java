package it.picus.geocoding.application;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Splits/composes the single "address" column of an organisation into street and civic number. */
public final class AddressParts {

    private static final Pattern SPLIT = Pattern.compile(
            "^(.*?)(?:\\s*,\\s*|\\s+)(\\d{1,5}(?:\\s*[/\\-]?\\s*[A-Za-z0-9]{1,6})?|[Ss]\\.?\\s?[Nn]\\.?\\s?[Cc]\\.?)\\s*$");

    private AddressParts() {}

    public record Parts(String street, String civic) {}

    public static Parts split(String address) {
        if (address == null || address.isBlank()) return new Parts("", "");
        String a = address.trim();
        Matcher m = SPLIT.matcher(a);
        if (m.matches() && !m.group(1).isBlank()) return new Parts(m.group(1).trim(), m.group(2).trim());
        return new Parts(a, "");
    }

    private static final Pattern NUMBER_MARK = Pattern.compile("(?i),?\\s*N[\\uFFFD\\u00B0\\u00BA]\\s*(?=\\d)");
    private static final Pattern TAIL = Pattern.compile(
            "(?i)\\s*(?:[-\\u2013,(]\\s*)?(?:c/o|presso|ex\\b|fraz\\.?|frazione|loc\\.?|localit[a\\u00E0]'?)\\s.*$|\\s*\\(.*$");
    private static final Pattern RANGE = Pattern.compile("^(.*?\\D)(\\d{1,5})\\s*/\\s*\\d{1,5}$");

    /**
     * Like {@link #split} but for geolocation only: drops "c/o ...", frazione/località tails, parenthetical notes and
     * "N°" marks, and keeps the first number of a "23/27" range. The stored address text is never changed by this.
     */
    private static final Pattern N_BEFORE_NUMBER = Pattern.compile("(?i)\\s+N\\.?\\s*(?=\\d)");
    private static final Pattern TRAILING_N = Pattern.compile("(?i)\\s+N\\.?$");
    private static final Pattern ACCESSORY = Pattern.compile("(?i)\\s*[-\\u2013,]?\\s*\\b(?:interno|int\\.|scala|piano|palazzo|pal\\.|stanza|edificio)\\b.*$");
    private static final Pattern MULTI_PART = Pattern.compile("^(\\d{1,5})\\s*[/-]\\s*([A-Za-z])\\s*[-/].*$");
    private static final Map<Pattern, String> ABBREVIATIONS = new LinkedHashMap<>();
    static {
        String[][] a = {{"p\\.?\\s?z+a|p\\.?\\s?za|pzza|pza", "Piazza"}, {"c\\.?\\s?so|cso", "Corso"}, {"c\\.?\\s?da|c/da|cda|contr\\.?", "Contrada"},
                {"v\\.?\\s?le|vle", "Viale"}, {"l\\.?\\s?go|lgo", "Largo"}, {"trav\\.?", "Traversa"}, {"str\\.?", "Strada"},
                {"p\\.?\\s?le|ple", "Piazzale"}, {"fraz\\.?", "Frazione"}, {"loc\\.?", "Localita"}};
        for (String[] e : a) ABBREVIATIONS.put(Pattern.compile("(?i)(?<![\\p{L}])(?:" + e[0] + ")(?![\\p{L}])\\.?"), e[1]);
    }

    /** Expands street-type abbreviations (P.ZZA, C.SO, C.DA, TRAV...) for search purposes only. */
    public static String expandAbbreviations(String street) {
        if (street == null) return "";
        String r = street;
        for (var e : ABBREVIATIONS.entrySet()) r = e.getKey().matcher(r).replaceAll(e.getValue());
        return r.replaceAll("\\s+", " ").trim();
    }

    /**
     * Like {@link #split} but for geolocation only: drops "c/o ...", frazione/località tails, interno/palazzo notes, parenthetical
     * notes and "N°" marks, expands street abbreviations, and reduces "23/27" or "6/L-M" to a civic ANNCSU can find.
     * The stored address text is never changed by this.
     */
    public static Parts splitForLocation(String address) {
        if (address == null || address.isBlank()) return new Parts("", "");
        String a = NUMBER_MARK.matcher(address.trim()).replaceAll(", ");
        String cut = TAIL.matcher(a).replaceAll("").trim();
        if (!cut.isEmpty()) a = cut;
        cut = ACCESSORY.matcher(a).replaceAll("").trim();
        if (!cut.isEmpty()) a = cut;
        a = N_BEFORE_NUMBER.matcher(a).replaceAll(", ");
        a = a.replaceAll("[\\s,.-]+$", "");
        Matcher r = RANGE.matcher(a);
        if (r.matches()) a = r.group(1) + r.group(2);
        Parts p = split(a);
        String street = TRAILING_N.matcher(p.street()).replaceAll("");
        String civic = p.civic();
        Matcher mp = MULTI_PART.matcher(civic);
        if (mp.matches()) civic = mp.group(1) + "/" + mp.group(2);
        return new Parts(expandAbbreviations(street), civic);
    }

    public static String street(String address) { return split(address).street(); }

    public static String civic(String address) { return split(address).civic(); }

    /** "Via Toledo" + "12" -> "Via Toledo, 12". */
    public static String compose(String street, String civic) {
        String s = street == null ? "" : street.trim();
        String c = civic == null ? "" : civic.trim();
        if (s.isEmpty()) return c.isEmpty() ? null : c;
        return c.isEmpty() ? s : s + ", " + c;
    }
}
