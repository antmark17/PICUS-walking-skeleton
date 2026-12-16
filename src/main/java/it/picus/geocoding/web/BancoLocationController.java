package it.picus.geocoding.web;

import it.picus.anncsu.api.AddressLookup;
import it.picus.integration.PlaceSearchService;
import it.picus.territory.api.TerritoryLookup;
import java.security.Principal;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * US-INT-02: ricerca e reverse per il luogo di un appuntamento (vedi {@link PlaceSearchService}). Sotto {@code /banco/**}: solo ruolo BANCO.
 */
@RestController
@RequestMapping("/banco/api/location")
public class BancoLocationController {
    private static final int MAX_TEXT = 120;
    private static final double REVERSE_METERS = 150;

    public record Results(List<PlaceSearchService.Place> items) {}
    public record Address(boolean available, String label) {}

    private final AddressLookup lookup;
    private final PlaceSearchService places;
    private final TerritoryLookup territories;
    private final RequestRateLimiter limiter;

    @Autowired
    public BancoLocationController(AddressLookup lookup, TerritoryLookup territories, PlaceSearchService places,
            @Value("${picus.geocoding.rate-limit.search-per-minute:300}") int searchPerMinute) {
        this.lookup = lookup;
        this.territories = territories;
        this.places = places;
        this.limiter = new RequestRateLimiter(searchPerMinute, 60_000, Clock.systemUTC());
    }

    @GetMapping("/search")
    public ResponseEntity<Results> search(@RequestParam String istat, @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "false") boolean thorough, Principal who) {
        if (!istat.matches("\\d{6}")) return ResponseEntity.badRequest().build();
        if (!limiter.tryAcquire(who.getName())) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        String text = q.strip().length() > MAX_TEXT ? q.strip().substring(0, MAX_TEXT) : q.strip();
        var town = territories.findMunicipality(istat).map(m -> m.name()).orElse(null);
        return ResponseEntity.ok(new Results(town == null ? List.of() : places.search(istat, town, text, thorough)));
    }

    @GetMapping("/reverse")
    public ResponseEntity<Address> reverse(@RequestParam String istat, @RequestParam double lat, @RequestParam double lon,
            Principal who) {
        if (!istat.matches("\\d{6}")) return ResponseEntity.badRequest().build();
        if (!limiter.tryAcquire(who.getName())) return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        if (!lookup.archiveInfo().available()) return ResponseEntity.ok(new Address(false, null));
        return ResponseEntity.ok(new Address(true, lookup.nearest(istat, lat, lon, REVERSE_METERS)
                .map(c -> PlaceSearchService.readable(c.street()) + " " + c.civic()).orElse(null)));
    }
}
