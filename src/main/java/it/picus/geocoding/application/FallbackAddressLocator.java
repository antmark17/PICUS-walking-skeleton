package it.picus.geocoding.application;

import it.picus.anncsu.api.AddressLookup;
import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.api.AddressResolution;
import it.picus.anncsu.api.CoordinatePrecision;
import it.picus.anncsu.api.GeoPoint;
import it.picus.anncsu.api.MatchQuality;
import it.picus.anncsu.api.ResolutionStatus;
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
        if (query == null) return none(LocationStatus.NOT_LOCATED, null, null, "Indirizzo mancante.");
        boolean noCivic = isBlank(query.civic());
        if (noCivic && (isBlank(query.street()) || isBlank(query.municipality()))) {
            return none(LocationStatus.NOT_LOCATED, null, null, "Comune e strada sono obbligatori.");
        }
        AddressResolution r = noCivic ? anncsu.resolveStreet(query) : anncsu.resolve(query);
        switch (r.status()) {
            case RESOLVED -> { return fromAnncsu(r); }
            case RESOLVED_STREET_LEVEL -> { return streetFromAnncsu(r); }
            case AMBIGUOUS_MUNICIPALITY, AMBIGUOUS_CIVIC -> { return none(LocationStatus.NEEDS_CONFIRMATION, r, null, r.message()); }
            case AMBIGUOUS_STREET -> {
                // ANNCSU cannot choose: the provider gets a second opinion, accepted only if it is unambiguous itself
                LocatedAddress g = viaFallback(query, r, noCivic);
                return g.coordinates() != null ? g : none(LocationStatus.NEEDS_CONFIRMATION, r, g.fallback(), r.message());
            }
            case RESOLVED_NO_COORDINATES, STREET_NOT_FOUND, CIVIC_NOT_FOUND, MUNICIPALITY_NOT_FOUND -> {
                LocatedAddress g = viaFallback(query, r, noCivic);
                if (g.coordinates() != null || g.fallback() != null && GeoapifyGeocodingFallback.isTransient(g.fallback())) return g;
                // last resort, still ANNCSU: a representative point of the street, when it is identified and well surveyed
                if (!noCivic && r.street() != null && r.municipality() != null) {
                    AddressResolution st = anncsu.resolveStreet(query);
                    if (st.status() == ResolutionStatus.RESOLVED_STREET_LEVEL) {
                        LocatedAddress rep = streetFromAnncsu(st);
                        return new LocatedAddress(rep.status(), rep.source(), rep.coordinates(), rep.level(), rep.reliability(), false,
                                rep.confidence(), rep.geocodedAt(), r, g.fallback(), "Civico non trovato: posizione rappresentativa della strada (approssimata).");
                    }
                }
                return g;
            }
            default -> { return none(LocationStatus.NOT_LOCATED, r, null, r.message()); }
        }
    }

    /**
     * Provider call for an address ANNCSU could not place. The municipality comes from ANNCSU when known; a municipality
     * ANNCSU does not cover is accepted only when the caller supplied its province, so the answer can be verified.
     */
    private LocatedAddress viaFallback(AddressQuery q, AddressResolution r, boolean noCivic) {
        var m = r.municipality();
        String name, code, provinceName;
        if (m != null) { name = m.name(); code = m.provinceCode(); provinceName = m.provinceName(); }
        else if (r.status() == ResolutionStatus.MUNICIPALITY_NOT_FOUND && !isBlank(q.province()) && !isBlank(q.municipality())) {
            name = q.municipality().trim(); code = q.province().trim().toUpperCase(); provinceName = null;
        } else {
            return none(LocationStatus.NOT_LOCATED, r, null, "Comune non verificabile: serve la provincia.");
        }
        var parsed = noCivic ? null : AddressNormalizer.parseCivic(q.civic());
        String number = parsed == null || parsed.exponent().equals("SNC") ? null : parsed.number() + parsed.exponent();
        String street = r.street() != null ? r.street().name() : q.street();
        GeocodingResult g = fallback.geocode(new GeocodingRequest(name, code, provinceName, street, number));
        if (!g.found()) return none(LocationStatus.NOT_LOCATED, r, g, g.message());
        boolean building = g.level() == GeocodeLevel.BUILDING;
        boolean usable = building && g.reliability() != Reliability.LOW && !noCivic;
        return new LocatedAddress(usable ? LocationStatus.LOCATED : LocationStatus.LOCATED_APPROXIMATE, LocationSource.GEOAPIFY,
                g.coordinates(), noCivic && building ? GeocodeLevel.STREET : g.level(), g.reliability(),
                usable && g.reliability() == Reliability.HIGH, g.confidence(), g.geocodedAt(), r, g,
                usable ? g.message() : "Posizione approssimata: non e' l'indirizzo esatto.");
    }

    private static LocatedAddress streetFromAnncsu(AddressResolution r) {
        GeoPoint p = r.point();
        return new LocatedAddress(LocationStatus.LOCATED_APPROXIMATE, LocationSource.ANNCSU, new Coordinates(p.latitude(), p.longitude()),
                GeocodeLevel.STREET, Reliability.MEDIUM, false, null, null, r, null, "Posizione rappresentativa della strada (approssimata).");
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }

    private static LocatedAddress fromAnncsu(AddressResolution r) {
        GeoPoint p = r.point();
        CoordinatePrecision prec = p.precision();
        Reliability rel = switch (prec) {
            case SURVEYED_UNDER_5M, DERIVED_UNDER_5M -> Reliability.HIGH;
            case SURVEYED_5M_OR_MORE, DERIVED_5M_OR_MORE -> Reliability.MEDIUM;
            case PORTAL_AUTOMATIC -> Reliability.LOW;
        };
        // a street chosen by civic, or despite a spelling difference, is never presented as an exact match
        boolean nameDoubt = r.streetMatch() == MatchQuality.FUZZY || r.streetMatch() == MatchQuality.PARTIAL;
        return new LocatedAddress(rel == Reliability.LOW || nameDoubt ? LocationStatus.LOCATED_APPROXIMATE : LocationStatus.LOCATED,
                LocationSource.ANNCSU, new Coordinates(p.latitude(), p.longitude()), GeocodeLevel.BUILDING,
                nameDoubt && rel == Reliability.HIGH ? Reliability.MEDIUM : rel, rel == Reliability.HIGH && !nameDoubt, null, null, r, null,
                nameDoubt ? "Strada riconosciuta con piccole differenze di scrittura: " + r.street().name() : prec.description());
    }

    private static LocatedAddress none(LocationStatus status, AddressResolution r, GeocodingResult g, String message) {
        return new LocatedAddress(status, LocationSource.NONE, null, null, null, false, null, null, r, g, message);
    }
}
