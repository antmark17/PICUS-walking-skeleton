package it.picus.territory.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.picus.anncsu.application.AddressNormalizer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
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

    public IstatMunicipalities(ObjectMapper mapper) {
        try (var in = new ClassPathResource("static/assets/picus-geo/campania-municipalities-2023.geojson").getInputStream()) {
            for (JsonNode feature : mapper.readTree(in).path("features")) {
                JsonNode p = feature.path("properties");
                Entry entry = new Entry(p.path("com_istat_code").asText(), p.path("name").asText(), p.path("prov_acr").asText());
                byName.computeIfAbsent(AddressNormalizer.normalize(entry.name()), k -> new ArrayList<>()).add(entry);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Confini ISTAT non leggibili", e);
        }
    }

    /** Exact (accent and case insensitive) name; the province, when known, must agree. No fuzzy guessing. */
    public Optional<Entry> resolve(String city, String provinceCode) {
        if (city == null || city.isBlank()) return Optional.empty();
        List<Entry> matches = byName.getOrDefault(AddressNormalizer.normalize(city), List.of()).stream()
                .filter(e -> provinceCode == null || provinceCode.isBlank() || e.provinceCode().equalsIgnoreCase(provinceCode))
                .toList();
        return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
    }
}
