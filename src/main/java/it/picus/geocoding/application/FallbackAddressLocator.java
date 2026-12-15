package it.picus.geocoding.application;

import it.picus.anncsu.api.AddressLookup;
import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.api.AddressResolution;
import it.picus.anncsu.api.CoordinatePrecision;
import it.picus.anncsu.api.GeoPoint;
import it.picus.anncsu.application.AddressNormalizer;
import it.picus.geocoding.api.AddressLocator;
import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.GeocodingFallback;
import it.picus.geocoding.api.GeocodingRequest;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.api.LocatedAddress;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.Reliability;
import org.springframework.stereotype.Service;

/**
 * ANNCSU first, always. Geoapify is consulted only when ANNCSU recognised (or could not find) the address but
 * holds no usable coordinates ({@code fallbackSuggested}); ambiguous input is returned to the user instead.
 */
@Service
public class FallbackAddressLocator implements AddressLocator {

    private final AddressLookup anncsu;
    private final GeocodingFallback fallback;

    public FallbackAddressLocator(AddressLookup anncsu, GeocodingFallback fallback) {
        this.anncsu = anncsu;
        this.fallback = fallback;
    }

    @Override
    public LocatedAddress locate(AddressQuery query) {
        if (query != null && isBlank(query.civic()) && !isBlank(query.street()) && !isBlank(query.municipality())) {
            return locateStreetOnly(query);
        }
        AddressResolution r = anncsu.resolve(query);
        switch (r.status()) {
            case RESOLVED -> { return fromAnncsu(r); }
            case AMBIGUOUS_MUNICIPALITY, AMBIGUOUS_STREET, AMBIGUOUS_CIVIC ->
                { return none(LocationStatus.NEEDS_CONFIRMATION, r, null, r.message()); }
            case RESOLVED_NO_COORDINATES, STREET_NOT_FOUND, CIVIC_NOT_FOUND -> { return viaFallback(query, r); }
            default -> { return none(LocationStatus.NOT_LOCATED, r, null, r.message()); }
        }
    }

    /**
     * No house number: ANNCSU cannot place a building, so only the provider is asked, for the street.
     * The answer is never exact; a municipality-level answer stays labelled as such.
     */
    private LocatedAddress locateStreetOnly(AddressQuery q) {
        var candidates = anncsu.searchMunicipalities(q.municipality(), 8).stream()
                .filter(m -> AddressNormalizer.sameName(m.name(), q.municipality()))
                .filter(m -> isBlank(q.province()) || q.province().trim().equalsIgnoreCase(m.provinceCode())
                        || AddressNormalizer.sameName(m.provinceName(), q.province()))
                .toList();
        if (candidates.size() != 1) {
            return none(LocationStatus.NOT_LOCATED, null, null, candidates.isEmpty()
                    ? "Comune non riconosciuto." : "Comune omonimo: indicare la provincia.");
        }
        var m = candidates.get(0);
        GeocodingResult g = fallback.geocode(new GeocodingRequest(m.name(), m.provinceCode(), m.provinceName(), q.street(), null));
        if (!g.found()) return none(LocationStatus.NOT_LOCATED, null, g, g.message());
        return new LocatedAddress(LocationStatus.LOCATED_APPROXIMATE, LocationSource.GEOAPIFY, g.coordinates(),
                g.level() == GeocodeLevel.BUILDING ? GeocodeLevel.STREET : g.level(), g.reliability(), false,
                g.confidence(), g.geocodedAt(), null, g, "Posizione approssimata: manca il numero civico.");
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }

    private LocatedAddress viaFallback(AddressQuery q, AddressResolution r) {
        var parsed = AddressNormalizer.parseCivic(q.civic());
        String number = parsed == null || parsed.exponent().equals("SNC") ? null : parsed.number() + parsed.exponent();
        String street = r.street() != null ? r.street().name() : q.street();
        var m = r.municipality();
        GeocodingResult g = fallback.geocode(new GeocodingRequest(m.name(), m.provinceCode(), m.provinceName(), street, number));
        if (!g.found()) return none(LocationStatus.NOT_LOCATED, r, g, g.message());
        boolean building = g.level() == GeocodeLevel.BUILDING;
        boolean usable = building && g.reliability() != Reliability.LOW;
        return new LocatedAddress(usable ? LocationStatus.LOCATED : LocationStatus.LOCATED_APPROXIMATE, LocationSource.GEOAPIFY,
                g.coordinates(), g.level(), g.reliability(), building && g.reliability() == Reliability.HIGH,
                g.confidence(), g.geocodedAt(), r, g, g.message());
    }

    private static LocatedAddress fromAnncsu(AddressResolution r) {
        GeoPoint p = r.point();
        CoordinatePrecision prec = p.precision();
        Reliability rel = switch (prec) {
            case SURVEYED_UNDER_5M, DERIVED_UNDER_5M -> Reliability.HIGH;
            case SURVEYED_5M_OR_MORE, DERIVED_5M_OR_MORE -> Reliability.MEDIUM;
            case PORTAL_AUTOMATIC -> Reliability.LOW;
        };
        return new LocatedAddress(rel == Reliability.LOW ? LocationStatus.LOCATED_APPROXIMATE : LocationStatus.LOCATED,
                LocationSource.ANNCSU, new Coordinates(p.latitude(), p.longitude()), GeocodeLevel.BUILDING, rel,
                rel == Reliability.HIGH, null, null, r, null, prec.description());
    }

    private static LocatedAddress none(LocationStatus status, AddressResolution r, GeocodingResult g, String message) {
        return new LocatedAddress(status, LocationSource.NONE, null, null, null, false, null, null, r, g, message);
    }
}
