package it.picus.geocoding.web;

import it.picus.anncsu.api.AddressLookup;
import it.picus.anncsu.api.AddressQuery;
import it.picus.territory.api.TerritoryLookup;
import java.security.Principal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-INT-02: ricerca e reverse per il luogo di un appuntamento, solo sull'archivio ANNCSU locale
 * (nessuna chiamata a servizi esterni o a pagamento). Sotto {@code /banco/**}: solo ruolo BANCO.
 */
@RestController
@RequestMapping("/banco/api/location")
public class BancoLocationController {
    private static final int MAX_TEXT = 120;
    private static final int LIMIT = 6;
    private static final double REVERSE_METERS = 150;
    private static final Pattern TRAILING_CIVIC = Pattern.compile("^(.*?)[\\s,]+(\\d{1,5}[\\s/]?[A-Za-z]{0,3})$");

    public record Point(String label, double latitude, double longitude, boolean approximate) {}
    public record Results(boolean available, List<Point> items) {}
    public record Address(boolean available, String label) {}

    private final AddressLookup lookup;
    private final TerritoryLookup territories;
    private final RequestRateLimiter limiter;

    @Autowired
    public BancoLocationController(AddressLookup lookup, TerritoryLookup territories,
            @Value("${picus.geocoding.rate-limit.search-per-minute:300}") int searchPerMinute) {
        this.lookup = lookup;
        this.territories = territories;
        this.limiter = new RequestRateLimiter(searchPerMinute, 60_000, Clock.systemUTC());
    }

    public record Centre(Double latitude, Double longitude) {}

    @GetMapping("/centre")
    public ResponseEntity<Centre> centre(@RequestParam String istat, Principal who) {
        if (!istat.matches("\\d{6}")) return ResponseEntity.badRequest().build();
        if (!limiter.tryAcquire(who.getName())) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        return ResponseEntity.ok(lookup.centre(istat).map(p -> new Centre(p.latitude(), p.longitude()))
                .orElse(new Centre(null, null)));
    }

    @GetMapping("/search")
    public ResponseEntity<Results> search(@RequestParam String istat, @RequestParam(defaultValue = "") String q, Principal who) {
        if (!istat.matches("\\d{6}")) return ResponseEntity.badRequest().build();
        if (!limiter.tryAcquire(who.getName())) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        if (!lookup.archiveInfo().available()) return ResponseEntity.ok(new Results(false, List.of()));
        String text = q.strip().length() > MAX_TEXT ? q.strip().substring(0, MAX_TEXT) : q.strip();
        var split = TRAILING_CIVIC.matcher(text);
        boolean hasCivic = split.matches();
        String streetText = hasCivic ? split.group(1) : text;
        var town = territories.findMunicipality(istat).map(m -> m.name()).orElse(null);
        var items = new ArrayList<Point>();
        if (town != null && streetText.length() >= 3) {
            for (var street : lookup.searchStreets(istat, streetText, LIMIT)) {
                if (hasCivic) {
                    lookup.searchCivics(istat, street.streetId(), split.group(2).strip(), 3).stream()
                            .filter(c -> c.point() != null).forEach(c -> items.add(new Point(street.name() + " " + c.label(),
                                    c.point().latitude(), c.point().longitude(), false)));
                } else {
                    var resolved = lookup.resolveStreet(new AddressQuery(town, null, street.name(), street.locality(), null));
                    if (resolved.hasCoordinates()) {
                        items.add(new Point(street.name(), resolved.point().latitude(), resolved.point().longitude(), true));
                    }
                }
                if (items.size() >= LIMIT) break;
            }
        }
        return ResponseEntity.ok(new Results(true, items.stream().limit(LIMIT).toList()));
    }

    @GetMapping("/reverse")
    public ResponseEntity<Address> reverse(@RequestParam String istat, @RequestParam double lat, @RequestParam double lon,
            Principal who) {
        if (!istat.matches("\\d{6}")) return ResponseEntity.badRequest().build();
        if (!limiter.tryAcquire(who.getName())) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        if (!lookup.archiveInfo().available()) return ResponseEntity.ok(new Address(false, null));
        return ResponseEntity.ok(new Address(true, lookup.nearest(istat, lat, lon, REVERSE_METERS)
                .map(c -> c.street() + " " + c.civic()).orElse(null)));
    }
}
