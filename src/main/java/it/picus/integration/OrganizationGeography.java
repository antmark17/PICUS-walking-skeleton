package it.picus.integration;

import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import it.picus.geocoding.application.OrganizationLocationService;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;
import it.picus.organizations.official.OrganizationOriginRepository;
import it.picus.territory.application.IstatMunicipalities;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Read model for the Banco's map and registry: registered address, origin and stored position. Never geocodes. */
@Component
public class OrganizationGeography {

    /** {@code precision}: precise, approx, confirm or none. Coordinates are present only for precise and approx. */
    public record Profile(String address, String city, String province, boolean official, String precision,
                          Double latitude, Double longitude) {
        public static final Profile EMPTY = new Profile("", "", "", false, "none", null, null);

        public String precisionLabel() {
            return switch (precision) {
                case "precise" -> "Posizione precisa";
                case "approx" -> "Posizione approssimativa";
                case "confirm" -> "Indirizzo da confermare";
                default -> "Senza posizione";
            };
        }
    }

    private final OrganizationRepository organizations;
    private final OrganizationOriginRepository origins;
    private final OrganizationLocationService locations;
    private final IstatMunicipalities istat;

    public OrganizationGeography(OrganizationRepository organizations, OrganizationOriginRepository origins,
            OrganizationLocationService locations, IstatMunicipalities istat) {
        this.organizations = organizations; this.origins = origins; this.locations = locations; this.istat = istat;
    }

    /** Callers authorize: exposed only through Banco pages. */
    public Map<UUID, Profile> profiles() {
        Map<UUID, String> officialProvinces = new HashMap<>();
        origins.findAll().forEach(o -> officialProvinces.put(o.organizationId(), o.provinceCode()));
        Map<UUID, Profile> result = new HashMap<>();
        for (Organization o : organizations.findAll()) {
            var stored = locations.current(o.id(), o.city(), o.address()).orElse(null);
            String province = officialProvinces.get(o.id());
            if (province == null && stored != null) province = stored.provinceCode();
            if (province == null) province = istat.resolve(o.city(), null).map(IstatMunicipalities.Entry::provinceCode).orElse("");
            String precision = precision(stored);
            boolean plotted = precision.equals("precise") || precision.equals("approx");
            result.put(o.id(), new Profile(text(o.address()), text(o.city()), province,
                    officialProvinces.containsKey(o.id()), precision,
                    plotted ? stored.coordinates().latitude() : null,
                    plotted ? stored.coordinates().longitude() : null));
        }
        return result;
    }

    static String precision(OrganizationLocation l) {
        if (l == null) return "none";
        if (l.hasPosition()) return l.status() == LocationStatus.LOCATED && l.exact() ? "precise" : "approx";
        return l.status() == LocationStatus.NEEDS_CONFIRMATION ? "confirm" : "none";
    }

    private static String text(String s) { return s == null ? "" : s; }
}
