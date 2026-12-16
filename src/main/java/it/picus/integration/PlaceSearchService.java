package it.picus.integration;

import it.picus.anncsu.api.AddressLookup;
import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.api.CivicRef;
import it.picus.anncsu.api.StreetRef;
import it.picus.anncsu.application.AddressNormalizer;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.GeocodingFallback;
import it.picus.geocoding.api.GeocodingRequest;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import it.picus.geocoding.api.Reliability;
import it.picus.geocoding.application.OrganizationLocationService;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import it.picus.territory.application.IstatMunicipalities;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * US-INT-02: trova il luogo di un appuntamento a partire da quello che una persona scrive davvero
 * («Via Roma 12, 84121 Salerno (SA)»). Fonti, in ordine: archivio ANNCSU locale, sedi gia posizionate del registro,
 * e solo su ricerca esplicita il servizio esterno, se configurato. Funziona anche senza archivio e senza chiave.
 */
@Service
public class PlaceSearchService {
    private static final int LIMIT = 6;
    private static final Pattern CIVIC = Pattern.compile("^(.*\\D)\\s+(\\d{1,5})\\s*(?:[/-]?\\s*(bis|ter|quater|[a-z]))?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CIVIC_WORD = Pattern.compile("\\b(?:n|nr|num|numero|civico)\\s*[.°º]?\\s*(?=\\d)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ROMAN = Pattern.compile("^(?:x{0,3})(?:ix|iv|v?i{0,3})$");

    /** {@code approximate}: il punto non identifica l'ingresso. {@code detail}: perche o di che cosa si tratta. */
    public record Place(String label, String detail, double latitude, double longitude, boolean approximate) {}

    record Query(String street, String civic) {}

    private final AddressLookup lookup;
    private final IstatMunicipalities istat;
    private final OrganizationRepository organizations;
    private final OrganizationLocationService locations;
    private final GeocodingFallback fallback;

    public PlaceSearchService(AddressLookup lookup, IstatMunicipalities istat, OrganizationRepository organizations,
            OrganizationLocationService locations, GeocodingFallback fallback) {
        this.lookup = lookup;
        this.istat = istat;
        this.organizations = organizations;
        this.locations = locations;
        this.fallback = fallback;
    }

    /**
     * @param townName comune scelto nel modulo
     * @param thorough true quando la persona chiede la ricerca (Invio): solo allora si interroga il servizio esterno
     */
    public List<Place> search(String istatCode, String townName, String text, boolean thorough) {
        Query query = parse(text, townName);
        if (query.street().length() < 3) return List.of();
        var places = new ArrayList<Place>();
        if (lookup.archiveInfo().available()) places.addAll(fromArchive(istatCode, townName, query));
        fromRegistry(townName, query).stream().limit(Math.max(0, LIMIT - places.size())).forEach(places::add);
        if (places.isEmpty() && thorough && fallback.isActive()) fromProvider(townName, query).ifPresent(places::add);
        return places.stream().limit(LIMIT).toList();
    }

    static Query parse(String text, String townName) {
        String value = text == null ? "" : text.replace('’', '\'');
        value = value.replaceAll("\\b\\d{5}\\b", " ").replaceAll("\\(\\s*[A-Za-z]{2}\\s*\\)", " ")
                .replaceAll("(?i)\\bs\\.?n\\.?c\\.?\\b", " ");
        value = CIVIC_WORD.matcher(value).replaceAll("");
        String town = AddressNormalizer.normalize(townName);
        var kept = new ArrayList<String>();
        for (String segment : value.split(",")) {
            String trimmed = segment.strip().replaceAll("\\s+", " ");
            String normal = AddressNormalizer.normalize(trimmed);
            if (normal.isEmpty() || !kept.isEmpty() && (normal.equals(town) || normal.matches("italia|campania|sa|na|av|bn|ce")
                    || normal.matches(Pattern.quote(town) + " (sa|na|av|bn|ce)"))) continue;
            kept.add(trimmed);
        }
        value = String.join(" ", kept);
        // «Via Roma 12 Salerno»: il comune dopo il civico non fa parte della via.
        if (townName != null && !townName.isBlank()) {
            value = value.replaceAll("(?i)(\\d[\\w/]*)\\s+" + Pattern.quote(townName) + "(\\s+(sa|na|av|bn|ce))?$", "$1");
        }
        var civic = CIVIC.matcher(value.strip());
        if (!civic.matches()) return new Query(value.strip(), null);
        String exponent = civic.group(3);
        return new Query(civic.group(1).strip().replaceAll("[\\s,-]+$", ""),
                civic.group(2) + (exponent == null ? "" : "/" + exponent.toUpperCase(Locale.ROOT)));
    }

    private List<Place> fromArchive(String istatCode, String townName, Query query) {
        var streets = lookup.searchStreets(istatCode, query.street(), LIMIT);
        var exact = new ArrayList<Place>();
        var near = new ArrayList<Place>();
        for (StreetRef street : streets) {
            if (query.civic() != null) {
                String number = query.civic().split("/")[0];
                var civics = lookup.searchCivics(istatCode, street.streetId(), number, 12).stream()
                        .filter(c -> c.point() != null).toList();
                var match = civics.stream().filter(c -> c.label().equalsIgnoreCase(query.civic())).findFirst()
                        .or(() -> civics.stream().filter(c -> c.label().equals(number)).findFirst());
                if (match.isPresent()) {
                    exact.add(civic(street, match.get(), match.get().label().equalsIgnoreCase(query.civic())
                            ? null : "Civico " + query.civic() + " non presente"));
                    continue;
                }
                representative(townName, street, "Civico " + query.civic() + " non trovato").ifPresent(near::add);
            } else {
                representative(townName, street, null).ifPresent(near::add);
            }
            if (exact.size() + near.size() >= LIMIT) break;
        }
        // Con un civico trovato, le vie dove manca sarebbero solo rumore.
        if (query.civic() == null || exact.isEmpty()) exact.addAll(near);
        return exact.stream().limit(LIMIT).toList();
    }

    private static Place civic(StreetRef street, CivicRef civic, String detail) {
        return new Place(readable(street.name()) + " " + civic.label(), detail, civic.point().latitude(),
                civic.point().longitude(), detail != null);
    }

    /** Punto rappresentativo della via: sempre approssimativo. */
    private java.util.Optional<Place> representative(String townName, StreetRef street, String detail) {
        var resolved = lookup.resolveStreet(new AddressQuery(townName, null, street.name(), street.locality(), null));
        if (!resolved.hasCoordinates()) return java.util.Optional.empty();
        return java.util.Optional.of(new Place(readable(street.name()), detail,
                resolved.point().latitude(), resolved.point().longitude(), true));
    }

    /** Sedi del registro nel comune, gia posizionate in precedenza: nessuna geocodifica. */
    private List<Place> fromRegistry(String townName, Query query) {
        String town = AddressNormalizer.normalize(townName);
        List<String> wanted = AddressNormalizer.tokens(AddressNormalizer.normalize(
                query.civic() == null ? query.street() : query.street() + " " + query.civic())).stream()
                .filter(t -> !AddressNormalizer.isStopword(t)).toList();
        var places = new ArrayList<Place>();
        if (wanted.isEmpty()) return places;
        for (Organization o : organizations.findAll()) {
            if (o.address() == null || o.address().isBlank() || !AddressNormalizer.normalize(o.city()).equals(town)) continue;
            var words = AddressNormalizer.tokens(AddressNormalizer.normalize(o.name() + " " + o.address()));
            if (!wanted.stream().allMatch(w -> words.stream().anyMatch(x -> x.startsWith(w)))) continue;
            locations.current(o.id(), o.city(), o.address()).filter(OrganizationLocation::hasPosition).ifPresent(l ->
                    places.add(new Place(readable(o.address()), "Sede di " + o.name(), l.coordinates().latitude(),
                            l.coordinates().longitude(), !(l.status() == LocationStatus.LOCATED && l.exact()))));
            if (places.size() >= LIMIT) break;
        }
        return places;
    }

    private java.util.Optional<Place> fromProvider(String townName, Query query) {
        var town = istat.resolve(townName, null).orElse(null);
        if (town == null) return java.util.Optional.empty();
        GeocodingResult found = fallback.geocode(new GeocodingRequest(townName, town.provinceCode(), null,
                query.street(), query.civic() == null ? null : query.civic().replace("/", "")));
        if (!found.found()) return java.util.Optional.empty();
        boolean precise = found.level() == GeocodeLevel.BUILDING && found.reliability() == Reliability.HIGH;
        return java.util.Optional.of(new Place(
                readable(query.street()) + (query.civic() == null ? "" : " " + query.civic()), null,
                found.coordinates().latitude(), found.coordinates().longitude(), !precise));
    }

    /** «VIA DELL'IRNO» → «Via dell'Irno»; le scritture gia miste restano come sono. */
    public static String readable(String raw) {
        if (raw == null) return "";
        String value = raw.strip();
        if (!value.equals(value.toUpperCase(Locale.ITALIAN))) return value;
        var out = new StringBuilder();
        String[] words = value.toLowerCase(Locale.ITALIAN).split(" ");
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (i > 0) out.append(' ');
            if (word.isEmpty()) continue;
            if (ROMAN.matcher(word).matches()) out.append(word.toUpperCase(Locale.ITALIAN));
            else if (i > 0 && word.matches("di|de|del|della|dello|dei|degli|delle|da|dal|dalla|e|in|a|al|alla")) out.append(word);
            else {
                int apostrophe = word.indexOf('\'');
                if (apostrophe > 0 && apostrophe < word.length() - 1) {
                    String article = word.substring(0, apostrophe + 1);
                    boolean preposition = i > 0 && article.matches("(d|l|dell|dall|all|nell|sull)'");
                    out.append(preposition ? article : capital(article)).append(capital(word.substring(apostrophe + 1)));
                } else out.append(capital(word));
            }
        }
        return out.toString();
    }

    private static String capital(String word) {
        return word.isEmpty() ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }
}
