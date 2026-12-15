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
