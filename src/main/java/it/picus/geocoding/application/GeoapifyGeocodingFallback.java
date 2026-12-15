package it.picus.geocoding.application;

import it.picus.anncsu.application.AddressNormalizer;
import it.picus.geocoding.api.GeocodingFallback;
import it.picus.geocoding.api.GeocodingRequest;
import it.picus.geocoding.api.GeocodingResult;
import it.picus.geocoding.api.GeocodingStatus;
import it.picus.geocoding.infrastructure.GeoapifyTransport;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Geoapify-backed fallback. Order of work: validate request, persistent cache, key / circuit-breaker / daily
 * budget checks, provider call, evaluation, caching of definitive outcomes. Transient failures (timeout,
 * quota, outage, key problems) are never cached. The API key and the request URL are never logged.
 */
@Service
public class GeoapifyGeocodingFallback implements GeocodingFallback {

    private static final Logger LOG = LoggerFactory.getLogger(GeoapifyGeocodingFallback.class);

    private final GeoapifyTransport transport;
    private final GeocodeCache cache;
    private final Clock clock;
    private final boolean enabled;
    private final boolean keyPresent;
    private final int dailyBudget;
    private final Duration positiveTtl, negativeTtl, quotaCooldown, keyCooldown;
    private final GeoapifyResponseEvaluator evaluator = new GeoapifyResponseEvaluator();

    private final GeocodeBudget budget;
    private Instant blockedUntil = Instant.MIN;
    private GeocodingStatus blockedReason;

    @Autowired
    public GeoapifyGeocodingFallback(GeoapifyTransport transport, GeocodeCache cache, GeocodeBudget budget,
            @Value("${picus.geocoding.enabled:true}") boolean enabled,
            @Value("${picus.geocoding.geoapify.api-key:}") String apiKey,
            @Value("${picus.geocoding.geoapify.daily-budget:2500}") int dailyBudget,
            @Value("${picus.geocoding.cache.positive-days:365}") long positiveDays,
            @Value("${picus.geocoding.cache.negative-days:30}") long negativeDays) {
        this(transport, cache, budget, Clock.systemUTC(), enabled, apiKey, dailyBudget, Duration.ofDays(positiveDays),
                Duration.ofDays(negativeDays), Duration.ofMinutes(15), Duration.ofMinutes(30));
    }

    /** Process-local budget: for tests and manual wiring only; the application uses the persistent one. */
    public GeoapifyGeocodingFallback(GeoapifyTransport transport, GeocodeCache cache, boolean enabled, String apiKey,
            int dailyBudget, long positiveDays, long negativeDays) {
        this(transport, cache, new GeocodeBudget.InMemory(), enabled, apiKey, dailyBudget, positiveDays, negativeDays);
    }

    GeoapifyGeocodingFallback(GeoapifyTransport transport, GeocodeCache cache, Clock clock, boolean enabled, String apiKey,
            int dailyBudget, Duration positiveTtl, Duration negativeTtl, Duration quotaCooldown, Duration keyCooldown) {
        this(transport, cache, new GeocodeBudget.InMemory(), clock, enabled, apiKey, dailyBudget, positiveTtl, negativeTtl,
                quotaCooldown, keyCooldown);
    }

    GeoapifyGeocodingFallback(GeoapifyTransport transport, GeocodeCache cache, GeocodeBudget budget, Clock clock, boolean enabled,
            String apiKey, int dailyBudget, Duration positiveTtl, Duration negativeTtl, Duration quotaCooldown, Duration keyCooldown) {
        this.budget = budget;
        this.transport = transport;
        this.cache = cache;
        this.clock = clock;
        this.enabled = enabled;
        this.keyPresent = apiKey != null && !apiKey.isBlank();
        this.dailyBudget = dailyBudget;
        this.positiveTtl = positiveTtl;
        this.negativeTtl = negativeTtl;
        this.quotaCooldown = quotaCooldown;
        this.keyCooldown = keyCooldown;
    }

    @Override
    public boolean isActive() { return enabled && keyPresent; }

    @Override
    public GeocodingResult geocode(GeocodingRequest req) {
        if (req == null || blank(req.municipality()) || blank(req.street())) {
            return GeocodingResult.failure(GeocodingStatus.INVALID_REQUEST, "Comune e strada sono obbligatori.");
        }
        Instant now = clock.instant();
        String key = cacheKey(req);
        var cached = cache.find(key, now);
        if (cached.isPresent()) return cached.get().asCached();

        if (!isActive()) {
            return GeocodingResult.failure(GeocodingStatus.API_KEY_MISSING,
                    "Geocodifica di riserva non attiva: chiave PICUS_GEOAPIFY_API_KEY non configurata.");
        }
        GeocodingResult gate = gate(now);
        if (gate != null) return gate;

        GeoapifyTransport.Response res;
        try {
            res = transport.search(params(req));
        } catch (GeoapifyTransport.TransportTimeoutException e) {
            LOG.warn("Geoapify: timeout");
            return GeocodingResult.failure(GeocodingStatus.TIMEOUT, "Il servizio di geocodifica non ha risposto in tempo.");
        } catch (GeoapifyTransport.TransportIoException e) {
            LOG.warn("Geoapify: errore di rete");
            return GeocodingResult.failure(GeocodingStatus.UNAVAILABLE, "Servizio di geocodifica non raggiungibile.");
        }

        int status = res.status();
        if (status == 401 || status == 403) {
            block(GeocodingStatus.API_KEY_REJECTED, keyCooldown, now);
            LOG.error("Geoapify: chiave API rifiutata (HTTP {}); fallback sospeso", status);
            return GeocodingResult.failure(GeocodingStatus.API_KEY_REJECTED, "Chiave API Geoapify rifiutata.");
        }
        if (status == 402 || status == 429) {
            block(GeocodingStatus.QUOTA_EXHAUSTED, quotaCooldown, now);
            LOG.warn("Geoapify: quota o limite di frequenza raggiunto (HTTP {}); fallback sospeso", status);
            return GeocodingResult.failure(GeocodingStatus.QUOTA_EXHAUSTED, "Quota del servizio di geocodifica esaurita.");
        }
        if (status >= 500) {
            LOG.warn("Geoapify: servizio non disponibile (HTTP {})", status);
            return GeocodingResult.failure(GeocodingStatus.UNAVAILABLE, "Servizio di geocodifica non disponibile.");
        }
        if (status != 200) {
            LOG.warn("Geoapify: richiesta rifiutata (HTTP {})", status);
            return GeocodingResult.failure(GeocodingStatus.INVALID_REQUEST, "Richiesta di geocodifica non accettata.");
        }

        GeocodingResult result = evaluator.evaluate(res.body(), req, now);
        if (result.status() == GeocodingStatus.UNAVAILABLE) return result; // unreadable body: do not cache
        Duration ttl = result.status() == GeocodingStatus.FOUND ? positiveTtl : negativeTtl;
        cache.store(key, result, now.plus(ttl));
        return result;
    }

    // ---- guards -------------------------------------------------------------------------------------------------

    private synchronized GeocodingResult gate(Instant now) {
        if (now.isBefore(blockedUntil)) {
            return GeocodingResult.failure(blockedReason, blockedReason == GeocodingStatus.QUOTA_EXHAUSTED
                    ? "Quota del servizio di geocodifica esaurita: nuovo tentativo piu' tardi."
                    : "Chiave API Geoapify rifiutata: fallback sospeso.");
        }
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        if (!budget.tryConsume(today, dailyBudget)) {
            return GeocodingResult.failure(GeocodingStatus.QUOTA_EXHAUSTED,
                    "Limite giornaliero di richieste di geocodifica raggiunto.");
        }
        return null;
    }

    private synchronized void block(GeocodingStatus reason, Duration d, Instant now) {
        blockedReason = reason;
        blockedUntil = now.plus(d);
    }

    // ---- request / key ------------------------------------------------------------------------------------------

    /** Only municipality, province, street and house number leave the system. */
    static Map<String, String> params(GeocodingRequest r) {
        Map<String, String> p = new LinkedHashMap<>();
        if (!blank(r.housenumber())) p.put("housenumber", r.housenumber().trim());
        p.put("street", r.street().trim());
        p.put("city", r.municipality().trim());
        p.put("country", "Italy");
        p.put("filter", "countrycode:it");
        p.put("lang", "it");
        p.put("limit", "5");
        p.put("format", "json");
        return p;
    }

    static String cacheKey(GeocodingRequest r) {
        String number = r.housenumber() == null ? "" : AddressNormalizer.normalizeExponent(r.housenumber());
        return "IT|" + AddressNormalizer.normalize(r.municipality()) + "|"
                + (r.provinceCode() == null ? "" : r.provinceCode().trim().toUpperCase()) + "|"
                + AddressNormalizer.normalize(r.street()) + "|" + number;
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
}
