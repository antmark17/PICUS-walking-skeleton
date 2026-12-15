package it.picus.geocoding.application;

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
    public static Parts splitForLocation(String address) {
        if (address == null || address.isBlank()) return new Parts("", "");
        String a = NUMBER_MARK.matcher(address.trim()).replaceAll(", ");
        String cut = TAIL.matcher(a).replaceAll("").trim();
        if (!cut.isEmpty()) a = cut;
        a = a.replaceAll("[\\s,.-]+$", "");
        Matcher r = RANGE.matcher(a);
        if (r.matches()) a = r.group(1) + r.group(2);
        return split(a);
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
