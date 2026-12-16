package it.picus.geocoding.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.picus.anncsu.application.AddressNormalizer;
import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.GeocodingRequest;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.api.GeocodingStatus;
import it.picus.geocoding.api.Reliability;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Validates a Geoapify forward-geocoding answer (format=json) against what was asked and classifies the best
 * candidate. Pure and deterministic: no I/O, so every rule is unit-tested with canned responses.
 */
public final class GeoapifyResponseEvaluator {

    static final double BUILDING_HIGH = 0.9, BUILDING_MEDIUM = 0.7, STREET_MEDIUM = 0.9, MIN_APPROXIMATE = 0.7;
    /** Two same-level candidates farther apart than this, with similar confidence, make the answer ambiguous. */
    static final double AMBIGUITY_METRES = 150.0;
    static final double AMBIGUITY_CONFIDENCE_GAP = 0.1;
    /** Several segments of the same street (full name match) within this distance are one street: a representative point is used. */
    static final double STREET_SPREAD_METRES = 2000.0;
    static final String DEFAULT_ATTRIBUTION = "© OpenStreetMap contributors; Powered by Geoapify";

    private final ObjectMapper mapper = new ObjectMapper();

    private record Candidate(Coordinates xy, GeocodeLevel level, double confidence, Double street, Double building,
                             String resultType, String matchType, String formatted, boolean provinceVerified, String attribution) {}

    public GeocodingResult evaluate(String json, GeocodingRequest req, Instant now) {
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (Exception e) {
            return GeocodingResult.failure(GeocodingStatus.UNAVAILABLE, "Risposta del provider non interpretabile.");
        }
        JsonNode results = root.path("results");
        if (!results.isArray()) {
            // tolerate format=geojson: features[].properties
            results = mapper.createArrayNode();
            for (JsonNode f : root.path("features")) ((com.fasterxml.jackson.databind.node.ArrayNode) results).add(f.path("properties"));
        }
        if (results.isEmpty()) return GeocodingResult.failure(GeocodingStatus.NOT_FOUND, "Nessun risultato dal provider.");

        List<Candidate> valid = new ArrayList<>();
        Rejects rejects = new Rejects();
        for (JsonNode r : results) {
            Candidate c = validate(r, req, rejects);
            if (c != null) valid.add(c);
        }
        if (valid.isEmpty()) return GeocodingResult.failure(GeocodingStatus.REJECTED, rejects.message());
        valid.sort(Comparator.<Candidate>comparingInt(c -> c.level().ordinal()).thenComparing(Comparator.comparingDouble(Candidate::confidence).reversed()));
        Candidate best = valid.get(0);
        Reliability rel = reliability(best);
        if (rel == null) {
            return new GeocodingResult(GeocodingStatus.LOW_CONFIDENCE, null, best.level(), null, best.confidence(), best.street(),
                    best.building(), best.resultType(), best.matchType(), best.formatted(), GeocodingResult.PROVIDER, best.attribution(),
                    now, best.provinceVerified(), false, best.level() == GeocodeLevel.MUNICIPALITY
                            ? "Il provider conosce solo il comune, non la strada: il centro del comune non e' una sede."
                            : "Affidabilita' del provider insufficiente.");
        }
        if (best.level() == GeocodeLevel.STREET) {
            // segments of one street: a representative point when they are close enough, otherwise ambiguous
            List<Candidate> group = new ArrayList<>();
            boolean far = false;
            for (Candidate c : valid) {
                if (c.level() != GeocodeLevel.STREET || reliability(c) == null || best.confidence() - c.confidence() > AMBIGUITY_CONFIDENCE_GAP) continue;
                if (metres(best.xy(), c.xy()) > STREET_SPREAD_METRES) far = true; else group.add(c);
            }
            if (!far) {
                Candidate rep = representative(group);
                return new GeocodingResult(GeocodingStatus.FOUND, rep.xy(), GeocodeLevel.STREET, rel, best.confidence(), best.street(),
                        best.building(), best.resultType(), best.matchType(), rep.formatted(), GeocodingResult.PROVIDER,
                        best.attribution(), now, best.provinceVerified(), false,
                        group.size() > 1 ? "Posizione rappresentativa della strada (approssimata)." : "Posizione approssimata: non e' l'indirizzo esatto.");
            }
            return new GeocodingResult(GeocodingStatus.AMBIGUOUS, null, best.level(), null, best.confidence(), best.street(),
                    best.building(), best.resultType(), best.matchType(), best.formatted(), GeocodingResult.PROVIDER,
                    best.attribution(), now, best.provinceVerified(), false, "Piu' posizioni plausibili e distanti: serve una conferma.");
        }
        for (Candidate other : valid.subList(1, valid.size())) {
            if (other.level() == best.level() && best.confidence() - other.confidence() <= AMBIGUITY_CONFIDENCE_GAP
                    && metres(best.xy(), other.xy()) > AMBIGUITY_METRES && reliability(other) != null) {
                return new GeocodingResult(GeocodingStatus.AMBIGUOUS, null, best.level(), null, best.confidence(), best.street(),
                        best.building(), best.resultType(), best.matchType(), best.formatted(), GeocodingResult.PROVIDER,
                        best.attribution(), now, best.provinceVerified(), false,
                        "Piu' posizioni plausibili e distanti: serve una conferma.");
            }
        }
        return new GeocodingResult(GeocodingStatus.FOUND, best.xy(), best.level(), rel, best.confidence(), best.street(),
                best.building(), best.resultType(), best.matchType(), best.formatted(), GeocodingResult.PROVIDER,
                best.attribution(), now, best.provinceVerified(), false,
                best.level() == GeocodeLevel.BUILDING ? "Posizione a livello di edificio." : "Posizione approssimata: non e' l'indirizzo esatto.");
    }

    /** The candidate closest to the centroid of the group. */
    private static Candidate representative(List<Candidate> group) {
        double lat = group.stream().mapToDouble(c -> c.xy().latitude()).average().orElse(0);
        double lon = group.stream().mapToDouble(c -> c.xy().longitude()).average().orElse(0);
        Coordinates centre = new Coordinates(lat, lon);
        return group.stream().min(Comparator.comparingDouble(c -> metres(centre, c.xy()))).orElseThrow();
    }

    /** Why candidates were discarded, kept for the diagnostic message (counts plus one example). */
    private static final class Rejects {
        private final java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        private String sample;

        Candidate no(String reason, JsonNode r) {
            counts.merge(reason, 1, Integer::sum);
            if (sample == null) sample = text(r, "formatted");
            return null;
        }

        String message() {
            StringBuilder b = new StringBuilder("Risultati scartati: ");
            counts.forEach((k, v) -> b.append(k).append(" (").append(v).append("), "));
            b.setLength(b.length() - 2);
            if (sample != null && !sample.isBlank()) b.append(". Es.: ").append(sample);
            return b.length() > 290 ? b.substring(0, 290) : b.toString();
        }
    }

    // ---- validation ---------------------------------------------------------------------------------------------

    private Candidate validate(JsonNode r, GeocodingRequest req, Rejects rj) {
        if (!r.has("lat") || !r.has("lon") || !r.get("lat").isNumber() || !r.get("lon").isNumber()) return rj.no("coordinate mancanti", r);
        double lat = r.get("lat").asDouble(), lon = r.get("lon").asDouble();
        if (lat < 35.5 || lat > 47.5 || lon < 6.0 || lon > 19.0) return rj.no("coordinate fuori Italia", r);
        if (!"it".equalsIgnoreCase(text(r, "country_code"))) return rj.no("paese diverso", r);

        // municipality
        boolean cityOk = false;
        for (String f : new String[] {"city", "town", "village", "municipality"}) {
            String v = text(r, f);
            if (!v.isEmpty() && AddressNormalizer.sameName(v, req.municipality())) { cityOk = true; break; }
        }
        if (!cityOk) return rj.no("comune diverso", r);

        // province: code if present, otherwise name; absent = unverifiable (reliability is capped later)
        boolean verified = false;
        String countyCode = text(r, "county_code"), county = text(r, "county");
        if (!countyCode.isEmpty() && req.provinceCode() != null) {
            if (!countyCode.equalsIgnoreCase(req.provinceCode())) return rj.no("provincia diversa", r);
            verified = true;
        } else if (!county.isEmpty() && req.provinceName() != null) {
            String nc = AddressNormalizer.normalize(county), np = AddressNormalizer.normalize(req.provinceName());
            if (!(nc.equals(np) || (" " + nc + " ").contains(" " + np + " "))) return rj.no("provincia diversa", r);
            verified = true;
        }

        JsonNode rank = r.path("rank");
        double confidence = num(rank, "confidence");
        Double street = rank.has("confidence_street_level") ? rank.get("confidence_street_level").asDouble() : null;
        Double building = rank.has("confidence_building_level") ? rank.get("confidence_building_level").asDouble() : null;
        String type = text(r, "result_type").toLowerCase();
        GeocodeLevel level;
        switch (type) {
            case "building", "amenity" -> {
                if (!streetOk(r, req)) return rj.no("strada diversa", r);
                if (!houseNumberOk(r, req)) return rj.no("civico diverso", r);
                level = GeocodeLevel.BUILDING;
            }
            case "street" -> {
                if (!streetOk(r, req)) return rj.no("strada diversa", r);
                level = GeocodeLevel.STREET;
            }
            case "suburb", "district", "city", "postcode", "locality", "county" -> level = GeocodeLevel.MUNICIPALITY;
            default -> { return rj.no("tipo di risultato non utilizzabile", r); }
        }
        JsonNode ds = r.path("datasource");
        String attribution = ds.has("attribution") && !ds.get("attribution").asText().isBlank()
                ? ds.get("attribution").asText() + "; Powered by Geoapify" : DEFAULT_ATTRIBUTION;
        return new Candidate(new Coordinates(lat, lon), level, confidence, street, building, type, text(rank, "match_type"),
                text(r, "formatted"), verified, attribution);
    }

    private static boolean streetOk(JsonNode r, GeocodingRequest req) {
        String s = text(r, "street");
        return !s.isEmpty() && AddressNormalizer.similarName(s, req.street());
    }

    private static boolean houseNumberOk(JsonNode r, GeocodingRequest req) {
        if (req.housenumber() == null) return false; // without a number a building cannot be confirmed
        var want = AddressNormalizer.parseCivic(req.housenumber());
        var got = AddressNormalizer.parseCivic(text(r, "housenumber"));
        return want != null && got != null && want.number() == got.number() && want.exponent().equals(got.exponent());
    }

    /** @return null when the candidate is too uncertain to be used at all */
    private static Reliability reliability(Candidate c) {
        switch (c.level()) {
            case BUILDING -> {
                double conf = Math.min(c.confidence(), c.building() == null ? 0 : c.building());
                if (conf >= BUILDING_HIGH) return c.provinceVerified() ? Reliability.HIGH : Reliability.MEDIUM;
                return conf >= BUILDING_MEDIUM ? Reliability.MEDIUM : null;
            }
            case STREET -> {
                double conf = c.street() == null ? c.confidence() : Math.min(c.confidence(), c.street());
                if (conf >= STREET_MEDIUM) return Reliability.MEDIUM;
                return conf >= MIN_APPROXIMATE ? Reliability.LOW : null;
            }
            default -> { return null; }   // the centre of a municipality is never a seat
        }
    }

    static double metres(Coordinates a, Coordinates b) {
        double dLat = Math.toRadians(b.latitude() - a.latitude()), dLon = Math.toRadians(b.longitude() - a.longitude());
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a.latitude())) * Math.cos(Math.toRadians(b.latitude())) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * 6_371_000 * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    private static String text(JsonNode n, String f) { return n.has(f) && !n.get(f).isNull() ? n.get(f).asText("").trim() : ""; }

    private static double num(JsonNode n, String f) { return n.has(f) && n.get(f).isNumber() ? n.get(f).asDouble() : 0.0; }
}
