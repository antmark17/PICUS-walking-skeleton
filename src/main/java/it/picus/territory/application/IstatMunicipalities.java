package it.picus.territory.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.picus.anncsu.application.AddressNormalizer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Campania municipalities taken from the ISTAT boundary file already served to the map. */
@Component
public class IstatMunicipalities {
    public record Entry(String code, String name, String provinceCode) {}

    private final Map<String, List<Entry>> byName = new HashMap<>();

    private final Map<String, Entry> byCode = new HashMap<>();
    private final Map<String, Set<String>> neighbors = new HashMap<>();

    public IstatMunicipalities(ObjectMapper mapper) {
        Map<String, Set<String>> segments = new HashMap<>();
        try (var in = new ClassPathResource("static/assets/picus-geo/campania-municipalities-2023.geojson").getInputStream()) {
            for (JsonNode feature : mapper.readTree(in).path("features")) {
                JsonNode p = feature.path("properties");
                Entry entry = new Entry(p.path("com_istat_code").asText(), p.path("name").asText(), p.path("prov_acr").asText());
                byCode.put(entry.code(), entry);
                JsonNode geometry = feature.path("geometry");
                JsonNode coordinates = geometry.path("coordinates");
                for (JsonNode polygon : "Polygon".equals(geometry.path("type").asText()) ? List.of(coordinates) : children(coordinates)) {
                    for (JsonNode ring : polygon) {
                        for (int i = 1; i < ring.size(); i++) {
                            String a = vertex(ring.get(i - 1)), b = vertex(ring.get(i));
                            if (!a.equals(b)) segments.computeIfAbsent(a.compareTo(b) < 0 ? a + b : b + a, k -> new HashSet<>()).add(entry.code());
                        }
                    }
                }
                byName.computeIfAbsent(AddressNormalizer.normalize(entry.name()), k -> new ArrayList<>()).add(entry);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Confini ISTAT non leggibili", e);
        }
        for (Set<String> sharing : segments.values()) {
            for (String a : sharing) for (String b : sharing) if (!a.equals(b)) neighbors.computeIfAbsent(a, k -> new HashSet<>()).add(b);
        }
    }

    private static List<JsonNode> children(JsonNode array) {
        List<JsonNode> list = new ArrayList<>();
        array.forEach(list::add);
        return list;
    }

    private static String vertex(JsonNode point) {
        return Math.round(point.get(0).asDouble() * 1e6) + "," + Math.round(point.get(1).asDouble() * 1e6) + ";";
    }

    public Collection<Entry> all() { return Collections.unmodifiableCollection(byCode.values()); }

    public Optional<Entry> byCode(String code) { return Optional.ofNullable(byCode.get(code)); }

    /** Municipalities sharing a stretch of boundary; empty for an island with a single municipality. */
    public Set<String> neighbors(String code) { return Set.copyOf(neighbors.getOrDefault(code, Set.of())); }

    /** Exact (accent and case insensitive) name; the province, when known, must agree. No fuzzy guessing. */
    public Optional<Entry> resolve(String city, String provinceCode) {
        if (city == null || city.isBlank()) return Optional.empty();
        List<Entry> matches = byName.getOrDefault(AddressNormalizer.normalize(city), List.of()).stream()
                .filter(e -> provinceCode == null || provinceCode.isBlank() || e.provinceCode().equalsIgnoreCase(provinceCode))
                .toList();
        return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
    }
}
