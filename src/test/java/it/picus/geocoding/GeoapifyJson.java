package it.picus.geocoding;

import java.util.ArrayList;
import java.util.List;

/** Canned Geoapify answers (format=json). No network, no credits. */
public final class GeoapifyJson {
    private final List<String> results = new ArrayList<>();

    public static GeoapifyJson response() { return new GeoapifyJson(); }

    /** A building-level hit for Via Toledo 12 in Napoli unless overridden through the builder. */
    public static Hit hit() { return new Hit(); }

    public GeoapifyJson add(Hit h) { results.add(h.json()); return this; }

    public String build() { return "{\"results\":[" + String.join(",", results) + "],\"query\":{\"text\":\"x\"}}"; }

    public static final class Hit {
        String city = "Napoli", countyCode = "NA", county = "Napoli", street = "Via Toledo", housenumber = "12",
               resultType = "building", countryCode = "it", matchType = "full_match";
        double lat = 40.8481, lon = 14.2497, confidence = 1.0, cStreet = 1.0, cBuilding = 1.0;
        boolean noCounty;

        public Hit city(String v) { city = v; return this; }
        public Hit county(String code, String name) { countyCode = code; county = name; return this; }
        public Hit noCounty() { noCounty = true; return this; }
        public Hit street(String v) { street = v; return this; }
        public Hit housenumber(String v) { housenumber = v; return this; }
        public Hit type(String v) { resultType = v; return this; }
        public Hit country(String v) { countryCode = v; return this; }
        public Hit at(double lat, double lon) { this.lat = lat; this.lon = lon; return this; }
        public Hit confidence(double overall, double street, double building) { confidence = overall; cStreet = street; cBuilding = building; return this; }

        String json() {
            StringBuilder sb = new StringBuilder("{");
            sb.append("\"country_code\":\"").append(countryCode).append("\",");
            if (!noCounty) {
                sb.append("\"county\":\"").append(county).append("\",");
                if (!countyCode.isEmpty()) sb.append("\"county_code\":\"").append(countyCode).append("\",");
            }
            sb.append("\"city\":\"").append(city).append("\",\"street\":\"").append(street).append("\",");
            if (housenumber != null) sb.append("\"housenumber\":\"").append(housenumber).append("\",");
            sb.append("\"lat\":").append(lat).append(",\"lon\":").append(lon).append(",");
            sb.append("\"formatted\":\"").append(street).append(' ').append(housenumber).append(", ").append(city).append("\",");
            sb.append("\"result_type\":\"").append(resultType).append("\",");
            sb.append("\"datasource\":{\"sourcename\":\"openstreetmap\",\"attribution\":\"© OpenStreetMap contributors\"},");
            sb.append("\"rank\":{\"confidence\":").append(confidence).append(",\"confidence_street_level\":").append(cStreet)
              .append(",\"confidence_building_level\":").append(cBuilding).append(",\"match_type\":\"").append(matchType).append("\"}}");
            return sb.toString();
        }
    }
}
