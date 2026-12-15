package it.picus.geocoding.application;

import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.application.AddressNormalizer;
import it.picus.geocoding.api.AddressLocator;
import it.picus.geocoding.api.GeocodingStatus;
import it.picus.geocoding.api.LocatedAddress;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Keeps the verified position of each organisation in step with its address. Deliberately NOT transactional:
 * the (possibly remote) geocoding runs before any write, and the single write is its own short transaction.
 * Never throws: saving an organisation must not depend on geocoding.
 */
@Service
public class OrganizationLocationService {

    private static final Logger LOG = LoggerFactory.getLogger(OrganizationLocationService.class);

    private final AddressLocator locator;
    private final OrganizationLocationStore store;
    private final Clock clock;

    @Autowired
    public OrganizationLocationService(AddressLocator locator, OrganizationLocationStore store) {
        this(locator, store, Clock.systemUTC());
    }

    OrganizationLocationService(AddressLocator locator, OrganizationLocationStore store, Clock clock) {
        this.locator = locator;
        this.store = store;
        this.clock = clock;
    }

    /** Text the position was computed for; a different text makes the stored position stale. */
    public static String fingerprint(String city, String address) {
        return AddressNormalizer.normalize(city) + "|" + AddressNormalizer.normalize(address);
    }

    /** The stored position, only if it still belongs to the current address text. */
    public Optional<OrganizationLocation> current(UUID organizationId, String city, String address) {
        String fp = fingerprint(city, address);
        return find(organizationId).filter(l -> l.fingerprint().equals(fp));
    }

    /**
     * Recomputes the position only when needed: a usable position for the same address text is kept untouched
     * (editing other fields never re-geocodes); a changed address always drops the previous coordinates.
     *
     * @param provinceHint sigla chosen in the form, used only to disambiguate homonymous municipalities
     */
    public OrganizationLocation refresh(UUID organizationId, String city, String address, String provinceHint) {
        Instant now = clock.instant();
        String fp = fingerprint(city, address);
        try {
            Optional<OrganizationLocation> existing = store.find(organizationId);
            if (existing.isPresent() && existing.get().fingerprint().equals(fp) && existing.get().hasPosition()
                    && existing.get().status() != LocationStatus.NOT_LOCATED) {
                return existing.get();
            }
            String province = blank(provinceHint) ? existing.filter(l -> l.fingerprint().equals(fp)).map(OrganizationLocation::provinceCode).orElse(null) : provinceHint;
            AddressParts.Parts parts = AddressParts.splitForLocation(address);
            OrganizationLocation result;
            if (blank(city) || blank(parts.street())) {
                result = unlocated(organizationId, fp, province, "INCOMPLETE", now);
            } else {
                LocatedAddress l = locator.locate(new AddressQuery(city, province, parts.street(), null, parts.civic()));
                result = new OrganizationLocation(organizationId, fp, l.status(), l.source(), l.coordinates(), l.level(),
                        l.reliability(), l.exact(), l.confidence(),
                        l.anncsu() != null && l.anncsu().municipality() != null ? l.anncsu().municipality().provinceCode() : province,
                        retryMarker(l),
                        l.geocodedAt() != null ? l.geocodedAt() : (l.coordinates() != null ? now : null), now);
            }
            store.save(result);
            return result;
        } catch (RuntimeException e) {
            LOG.warn("Aggiornamento posizione organizzazione non riuscito: {}", e.getClass().getSimpleName());
            return unlocated(organizationId, fp, provinceHint, "ERROR", now);
        }
    }

    public Optional<OrganizationLocation> find(UUID organizationId) {
        try { return store.find(organizationId); } catch (RuntimeException e) { return Optional.empty(); }
    }

    /** Provider outcomes that say nothing about the address (no key, quota, timeout...): the position must be retried later. */
    private static final java.util.Set<GeocodingStatus> TRANSIENT = java.util.EnumSet.of(GeocodingStatus.API_KEY_MISSING,
            GeocodingStatus.API_KEY_REJECTED, GeocodingStatus.QUOTA_EXHAUSTED, GeocodingStatus.TIMEOUT, GeocodingStatus.UNAVAILABLE);

    private static String retryMarker(LocatedAddress l) {
        if (l.status() == LocationStatus.NOT_LOCATED && l.fallback() != null && TRANSIENT.contains(l.fallback().status())) {
            return OrganizationLocation.RETRY_PREFIX + l.fallback().status().name();
        }
        return l.anncsu() == null ? null : l.anncsu().status().name();
    }

    private static OrganizationLocation unlocated(UUID id, String fp, String province, String reason, Instant now) {
        return new OrganizationLocation(id, fp, LocationStatus.NOT_LOCATED, LocationSource.NONE, null, null, null, false, null,
                province, reason, null, now);
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
}
