package it.picus.geocoding.web;

import it.picus.anncsu.api.AddressLookup;
import it.picus.geocoding.application.AddressVerification;
import it.picus.geocoding.application.AddressVerificationService;
import java.security.Principal;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Address search and verification for the Banco registry forms. Lives under {@code /banco/**}, which the security
 * configuration already restricts to the BANCO role; verification is a CSRF-protected POST and rate limited.
 * Searches only read the local ANNCSU archive; verification may consult the (cached) Geoapify fallback.
 * Responses never contain coordinates.
 */
@RestController
@RequestMapping("/banco/api/address")
public class BancoAddressController {

    private static final int MAX_TEXT = 120;
    private static final int LIMIT = 8;

    public record Municipality(String istat, String name, String province, String provinceName) {}
    public record Street(long id, String name, String locality) {}
    public record Civic(String label) {}
    public record Items<T>(boolean available, List<T> items) {}

    private final AddressLookup lookup;
    private final AddressVerificationService verification;
    private final RequestRateLimiter searchLimiter;
    private final RequestRateLimiter verifyLimiter;

    @Autowired
    public BancoAddressController(AddressLookup lookup, AddressVerificationService verification,
            @Value("${picus.geocoding.rate-limit.search-per-minute:300}") int searchPerMinute,
            @Value("${picus.geocoding.rate-limit.verify-per-minute:20}") int verifyPerMinute) {
        this(lookup, verification, new RequestRateLimiter(searchPerMinute, 60_000, Clock.systemUTC()),
                new RequestRateLimiter(verifyPerMinute, 60_000, Clock.systemUTC()));
    }

    BancoAddressController(AddressLookup lookup, AddressVerificationService verification,
            RequestRateLimiter searchLimiter, RequestRateLimiter verifyLimiter) {
        this.lookup = lookup;
        this.verification = verification;
        this.searchLimiter = searchLimiter;
        this.verifyLimiter = verifyLimiter;
    }

    @GetMapping("/municipalities")
    public ResponseEntity<Items<Municipality>> municipalities(@RequestParam(defaultValue = "") String q, Principal who) {
        if (!searchLimiter.tryAcquire(key(who))) return tooMany();
        if (!lookup.archiveInfo().available()) return ResponseEntity.ok(new Items<>(false, List.of()));
        var items = lookup.searchMunicipalities(clip(q), LIMIT).stream()
                .map(m -> new Municipality(m.istatCode(), m.name(), m.provinceCode(), m.provinceName())).toList();
        return ResponseEntity.ok(new Items<>(true, items));
    }

    @GetMapping("/streets")
    public ResponseEntity<Items<Street>> streets(@RequestParam String istat, @RequestParam(defaultValue = "") String q, Principal who) {
        if (!istat.matches("\\d{6}")) return ResponseEntity.badRequest().build();
        if (!searchLimiter.tryAcquire(key(who))) return tooMany();
        if (!lookup.archiveInfo().available()) return ResponseEntity.ok(new Items<>(false, List.of()));
        var items = lookup.searchStreets(istat, clip(q), LIMIT).stream()
                .map(s -> new Street(s.streetId(), s.name(), s.locality())).toList();
        return ResponseEntity.ok(new Items<>(true, items));
    }

    @GetMapping("/civics")
    public ResponseEntity<Items<Civic>> civics(@RequestParam String istat, @RequestParam long street,
            @RequestParam(defaultValue = "") String q, Principal who) {
        if (!istat.matches("\\d{6}")) return ResponseEntity.badRequest().build();
        if (!searchLimiter.tryAcquire(key(who))) return tooMany();
        if (!lookup.archiveInfo().available()) return ResponseEntity.ok(new Items<>(false, List.of()));
        var items = lookup.searchCivics(istat, street, clip(q), LIMIT).stream().map(c -> new Civic(c.label())).toList();
        return ResponseEntity.ok(new Items<>(true, items));
    }

    @PostMapping("/verify")
    public ResponseEntity<AddressVerification> verify(@RequestParam String municipality,
            @RequestParam(required = false) String province, @RequestParam String street, @RequestParam String civic, Principal who) {
        if (!verifyLimiter.tryAcquire(key(who))) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(AddressVerification.idle("Troppe verifiche ravvicinate: riprova tra qualche istante."));
        }
        return ResponseEntity.ok(verification.verify(clip(municipality), clip(province), clip(street), clip(civic)));
    }

    private static <T> ResponseEntity<T> tooMany() { return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build(); }

    private static String key(Principal p) { return p == null ? "anonymous" : p.getName(); }

    private static String clip(String s) { return s == null ? null : (s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s); }
}
